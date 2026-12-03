import {
  ChangeDetectionStrategy,
  Component,
  OnDestroy,
  OnInit,
  computed,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { PERFIL_GESTOR_UNIDADE } from '../../../core/config/perfis';
import { AnalistaService } from '../../../core/services/analista.service';
import { AuthService } from '../../../core/services/auth.service';
import { ChamadoService } from '../../../core/services/chamado.service';
import { SlaService } from '../../../core/services/sla.service';
import { ToastService } from '../../../core/services/toast.service';
import { Analista } from '../../../shared/models/analista.model';
import {
  AnexoApiResponse,
  CANAIS_ORIGEM,
  CanalOrigem,
  ChamadoDetalhe,
  ChamadoResumo,
  DirecaoContato,
  ItemSlaDetalhe,
  EscalonamentoRequest,
  FechamentoRequest,
  ItemVerificacao,
  MensagemChatItem,
  MotivoEspera,
  PrioridadeChamado,
  PrioridadeRequest,
  ResolucaoRequest,
  StatusChamado,
  RegistroContatoRequest,
  RetornoFornecedorRequest,
  StatusRequest,
  VerificacaoEncerramento,
} from '../../../shared/models/chamado.model';
import { extrairMensagensErro } from '../../../shared/utils/api-error';
import { ChatThreadComponent } from '../../../shared/components/chat-thread/chat-thread';
import {
  emailValido,
  normalizarEmail,
  normalizarTelefone,
  telefoneValido,
} from '../../../shared/utils/contato';

const TAMANHO_MINIMO_JUSTIFICATIVA_ENCERRAMENTO = 15;

@Component({
  selector: 'app-detalhe-chamado',
  imports: [RouterLink, ChatThreadComponent],
  templateUrl: './detalhe-chamado.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DetalheChamado implements OnInit, OnDestroy {
  private readonly route = inject(ActivatedRoute);
  private readonly analistaService = inject(AnalistaService);
  private readonly chamadoService = inject(ChamadoService);
  private readonly authService = inject(AuthService);
  private readonly toast = inject(ToastService);
  protected readonly slaService = inject(SlaService);

  protected readonly carregando = signal(true);
  protected readonly salvando = signal(false);
  protected readonly erro = signal<string | null>(null);
  protected readonly chamado = signal<ChamadoDetalhe | null>(null);

  // Estados do Modal de Alteração de Status (HU12)
  protected readonly modalStatusAberto = signal(false);
  protected readonly statusSelecionado = signal<StatusChamado | null>(null);
  protected readonly motivoEsperaSelecionado = signal<MotivoEspera>('SOLICITANTE');
  protected readonly motivoCancelamentoTexto = signal('');

  // Estados da Matriz 3D (HU04) e Modal
  protected readonly modalPrioridadeAberto = signal(false);
  protected readonly severidade = signal<number>(2);
  protected readonly urgencia = signal<number>(2);
  protected readonly impacto = signal<number>(2);
  protected readonly prioridadeManual = signal<PrioridadeChamado | null>(null);
  protected readonly justificativaPrioridade = signal('');
  protected readonly salvandoPrioridade = signal(false);

  // Estados da Galeria Oculta de Anexos e Auditoria (HU21 / RN06 / M12)
  protected readonly anexosChamado = signal<AnexoApiResponse[]>([]);
  protected readonly anexoParaConfirmar = signal<AnexoApiResponse | null>(null);
  protected readonly carregandoAnexoId = signal<string | null>(null);
  protected readonly enviandoAnexo = signal(false);
  protected readonly enviandoChat = signal(false);
  protected readonly anexosRevelados = signal<Record<string, { url: string; mimeType: string; nome: string }>>({});

  protected readonly mensagensChat = computed<MensagemChatItem[]>(() => {
    const item = this.chamado();
    if (!item?.registrosContato?.length) return [];
    return item.registrosContato.map((c) => ({
      id: c.id,
      canal: c.canal,
      direcao: c.direcao,
      conteudo: c.conteudo,
      dataHoraLocal: c.dataHoraLocal,
      autorNome:
        c.direcao === 'RECEBIDO'
          ? c.solicitanteNome
          : c.registradoPor?.trim() || 'Equipe de Suporte',
      interna: Boolean(c.interna),
    }));
  });

  protected readonly podeVisualizarAnexos = computed<boolean>(() => {
    const perfil = this.authService.usuario()?.perfil;
    return perfil === 'ANALISTA_SUPORTE' || perfil === 'SOLICITANTE';
  });

  protected readonly podeAnexarNoDetalhe = computed<boolean>(() => {
    const perfil = this.authService.usuario()?.perfil;
    return (
      !this.chamadoEncerrado() &&
      this.anexosChamado().length < 5 &&
      (perfil === 'ANALISTA_SUPORTE' || perfil === 'ADMIN' || perfil === 'SOLICITANTE')
    );
  });

  protected readonly somaNotas = computed<number>(() => {
    return this.severidade() + this.urgencia() + this.impacto();
  });

  protected readonly prioridadeSugerida = computed<PrioridadeChamado>(() => {
    const soma = this.somaNotas();
    if (soma <= 4) return 'BAIXA';
    if (soma <= 6) return 'MEDIA';
    return 'ALTA';
  });

  protected readonly metaReferenciaTexto = computed<string>(() => {
    const prio = this.prioridadeSugerida();
    if (prio === 'ALTA') return '1ª resposta 15 min · resolução 2 h';
    if (prio === 'MEDIA') return '1ª resposta 1 h · resolução 8 h';
    return '1ª resposta 4 h · resolução 3 dias úteis';
  });

  protected readonly prioridadeFinalEfetiva = computed<PrioridadeChamado>(() => {
    return this.prioridadeManual() ?? this.prioridadeSugerida();
  });

  protected readonly temDivergencia = computed<boolean>(() => {
    return this.prioridadeFinalEfetiva() !== this.prioridadeSugerida();
  });

  protected readonly justificativaValida = computed<boolean>(() => {
    if (!this.temDivergencia()) return true;
    return this.justificativaPrioridade().trim().length >= 10;
  });

  protected readonly slaItensDinamicos = computed<ItemSlaDetalhe[]>(() => {
    const item = this.chamado();
    if (!item) return [];

    const finalizado =
      item.status === 'RESOLVIDO' ||
      item.status === 'FECHADO' ||
      item.status === 'CANCELADO' ||
      item.status === 'MESCLADO';

    const timestampAbertura = this.slaService.parseData(item.aberto_em_iso ?? item.aberto_em);

    // Regra de auditoria: chamados finalizados congelam no instante de encerramento/cancelamento (não leem agora());
    // chamados ativos (inclusive estourados) seguem incrementando via signal agora() até serem resolvidos ou cancelados.
    const timestampReferencia = finalizado
      ? this.obterTimestampFinalizacaoAuditoria(item, timestampAbertura)
      : this.slaService.agora();

    const dataAbertura = isNaN(timestampAbertura) ? timestampReferencia : timestampAbertura;
    const decorridoMinutos = Math.max(0, Math.floor((timestampReferencia - dataAbertura) / 60000));

    // 1. Triagem
    const temTriagem = Boolean(item.prioridade || item.prioridade_final || item.prioridade_sugerida);
    let triagemTexto = 'Em andamento na fila';
    let triagemProgresso = Math.min(100, Math.max(10, Math.round((decorridoMinutos / 15) * 100)));
    let triagemEstilo = 'bg-[#14b8a6]';

    if (temTriagem) {
      triagemTexto = 'Cumprida';
      triagemProgresso = 100;
      triagemEstilo = 'bg-[#22c55e]';
    } else if (item.status === 'CANCELADO') {
      triagemTexto = 'Encerrada (cancelado)';
      triagemProgresso = 0;
      triagemEstilo = 'bg-[#94a3b8]';
    } else if (item.status === 'MESCLADO') {
      triagemTexto = 'Incorporada ao principal';
      triagemProgresso = 0;
      triagemEstilo = 'bg-[#94a3b8]';
    } else if (item.status === 'RESOLVIDO' || item.status === 'FECHADO') {
      triagemTexto = `Finalizado sem triagem (${this.slaService.formatarTempo(decorridoMinutos)})`;
      triagemProgresso = 100;
      triagemEstilo = 'bg-[#22c55e]';
    } else if (decorridoMinutos > 15) {
      triagemTexto = `Estourada · +${this.slaService.formatarTempo(decorridoMinutos - 15)}`;
      triagemProgresso = 100;
      triagemEstilo = 'bg-[#dc2626]';
    } else if (triagemProgresso >= 80) {
      triagemTexto = `Em risco · restam ${15 - decorridoMinutos} min`;
      triagemEstilo = 'bg-[#f59e0b]';
    } else {
      triagemTexto = `Em andamento · restam ${15 - decorridoMinutos} min`;
    }

    // 2. Primeira resposta
    const temPrimeiraResposta = Boolean(item.primeira_resposta_em || item.primeira_resposta_em_iso);
    let respTexto = 'Aguardando 1ª ação';
    let respProgresso = Math.min(100, Math.max(10, Math.round((decorridoMinutos / 15) * 100)));
    let respEstilo = 'bg-[#9aa2b1]';

    if (temPrimeiraResposta) {
      const tsResposta = this.slaService.parseData(item.primeira_resposta_em_iso ?? item.primeira_resposta_em);
      if (!isNaN(tsResposta) && !isNaN(timestampAbertura)) {
        const minutosResposta = Math.max(0, Math.floor((tsResposta - dataAbertura) / 60000));
        respProgresso = 100;
        if (minutosResposta <= 15) {
          respTexto =
            minutosResposta === 0
              ? 'Cumprida em < 1 min'
              : `Cumprida em ${this.slaService.formatarTempo(minutosResposta)}`;
          respEstilo = 'bg-[#22c55e]';
        } else {
          respTexto = `Estourada · respondido em ${this.slaService.formatarTempo(minutosResposta)}`;
          respEstilo = 'bg-[#dc2626]';
        }
      } else {
        respTexto = 'Respondido pelo suporte';
        respProgresso = 100;
        respEstilo = 'bg-[#22c55e]';
      }
    } else if (item.status === 'CANCELADO') {
      respTexto = 'Encerrada (cancelado)';
      respProgresso = 0;
      respEstilo = 'bg-[#94a3b8]';
    } else if (item.status === 'MESCLADO') {
      respTexto = 'Incorporada ao principal';
      respProgresso = 0;
      respEstilo = 'bg-[#94a3b8]';
    } else if (item.status === 'RESOLVIDO' || item.status === 'FECHADO') {
      respTexto = `Encerrado em ${this.slaService.formatarTempo(decorridoMinutos)}`;
      respProgresso = 100;
      respEstilo = 'bg-[#22c55e]';
    } else if (decorridoMinutos > 15) {
      respTexto = `Estourada · +${this.slaService.formatarTempo(decorridoMinutos - 15)}`;
      respProgresso = 100;
      respEstilo = 'bg-[#dc2626]';
    } else if (respProgresso >= 80) {
      respTexto = `Em risco · restam ${15 - decorridoMinutos} min`;
      respEstilo = 'bg-[#f59e0b]';
    }

    // 3. Resolução
    const prio = item.prioridade ?? item.prioridade_final ?? item.prioridade_sugerida;
    let metaMinutos = 120; // Padrão Alta = 2h
    let metaTexto = '2 h';
    if (prio === 'MEDIA') {
      metaMinutos = 480;
      metaTexto = '8 h úteis';
    } else if (prio === 'BAIXA') {
      metaMinutos = 1440;
      metaTexto = '3 dias úteis';
    }

    const resolProgresso = Math.round((decorridoMinutos / metaMinutos) * 100);
    const restantes = metaMinutos - decorridoMinutos;
    let resolTexto = `Dentro da meta · restam ${this.slaService.formatarTempo(restantes)}`;
    let resolEstilo = 'bg-[#22c55e]';
    let resolBarra = Math.min(100, Math.max(5, resolProgresso));

    if (item.status === 'RESOLVIDO' || item.status === 'FECHADO') {
      resolTexto = `Cumprida em ${this.slaService.formatarTempo(decorridoMinutos)}`;
      resolBarra = 100;
      resolEstilo = 'bg-[#22c55e]';
    } else if (item.status === 'CANCELADO') {
      resolTexto = `Cancelado após ${this.slaService.formatarTempo(decorridoMinutos)}`;
      resolBarra = 0;
      resolEstilo = 'bg-[#94a3b8]';
    } else if (item.status === 'MESCLADO') {
      resolTexto = 'Incorporado ao chamado principal';
      resolBarra = 0;
      resolEstilo = 'bg-[#94a3b8]';
    } else if (item.status === 'AGUARDANDO') {
      resolTexto = 'Pausado (aguardando retorno)';
      resolEstilo = 'bg-[#9aa2b1]';
    } else if (decorridoMinutos > metaMinutos) {
      resolTexto = `Estourado · +${this.slaService.formatarTempo(decorridoMinutos - metaMinutos)}`;
      resolBarra = 100;
      resolEstilo = 'bg-[#dc2626]';
    } else if (resolProgresso >= 80) {
      resolTexto = `Em risco · restam ${this.slaService.formatarTempo(restantes)}`;
      resolBarra = Math.min(100, resolProgresso);
      resolEstilo = 'bg-[#f59e0b]';
    }

    return [
      {
        etapa: 'Triagem',
        meta: '15 min',
        situacaoTexto: triagemTexto,
        progresso: triagemProgresso,
        estiloBarra: triagemEstilo,
      },
      {
        etapa: 'Primeira resposta',
        meta: '15 min',
        situacaoTexto: respTexto,
        progresso: respProgresso,
        estiloBarra: respEstilo,
      },
      {
        etapa: 'Resolução',
        meta: metaTexto,
        situacaoTexto: resolTexto,
        progresso: resolBarra,
        estiloBarra: resolEstilo,
      },
    ];
  });

  /**
   * Obtém o instante imutável de encerramento/cancelamento para congelar o contador de auditoria.
   * Nunca retorna Date.now() para status finalizados.
   */
  private obterTimestampFinalizacaoAuditoria(item: ChamadoDetalhe, timestampAbertura: number): number {
    if (item.status === 'RESOLVIDO' || item.status === 'FECHADO') {
      const resolvido = this.slaService.parseData(item.resolvido_em_iso ?? item.resolvido_em);
      if (!isNaN(resolvido)) return resolvido;
    }

    const tiposAlvo =
      item.status === 'CANCELADO'
        ? ['CHAMADO_CANCELADO']
        : item.status === 'MESCLADO'
          ? ['CHAMADO_MESCLADO']
          : ['CHAMADO_RESOLVIDO', 'CHAMADO_FECHADO'];

    const historico = item.historico ?? [];
    for (let i = historico.length - 1; i >= 0; i--) {
      const ev = historico[i];
      if (tiposAlvo.includes(ev.tipo)) {
        const ts = this.slaService.parseData(ev.ocorridoEmIso ?? ev.dataCompleta);
        if (!isNaN(ts)) return ts;
      }
    }

    for (let i = historico.length - 1; i >= 0; i--) {
      const ts = this.slaService.parseData(historico[i].ocorridoEmIso ?? historico[i].dataCompleta);
      if (!isNaN(ts)) return ts;
    }

    return isNaN(timestampAbertura) ? 0 : timestampAbertura;
  }

  // Estados do Modal de Resolução (HU06)
  protected readonly modalResolucaoAberto = signal(false);
  protected readonly resolucaoTexto = signal('');
  protected readonly causaRaizTexto = signal('');
  protected readonly possivelRecorrenciaCheck = signal(false);
  protected readonly resolucaoTocou = signal(false);

  protected readonly sugestoesCausaRaiz = [
    'Falha de hardware',
    'Falha de software / bug',
    'Configuração incorreta',
    'Instabilidade de rede / conectividade',
    'Erro operacional / usuário',
    'Problema com fornecedor externo',
  ];

  /** Enquanto espera o fornecedor (HU07), só o retorno tira o chamado de AGUARDANDO. */
  protected readonly aguardandoFornecedor = computed(() => {
    const c = this.chamado();
    return c?.status === 'AGUARDANDO' && c.motivo_espera === 'FORNECEDOR';
  });

  protected readonly podeResolver = computed(() => {
    const s = this.chamado()?.status;
    return (s === 'EM_ATENDIMENTO' || s === 'AGUARDANDO') && !this.aguardandoFornecedor();
  });

  protected readonly modalEncerramentoAberto = signal(false);
  protected readonly carregandoVerificacao = signal(false);
  protected readonly verificacaoEncerramento = signal<VerificacaoEncerramento | null>(null);
  protected readonly justificativaSemCausaRaiz = signal('');
  protected readonly errosEncerramento = signal<string[]>([]);
  protected readonly tamanhoMinimoJustificativaEncerramento = TAMANHO_MINIMO_JUSTIFICATIVA_ENCERRAMENTO;

  protected readonly podeEncerrar = computed(() => this.chamado()?.status === 'RESOLVIDO');

  protected readonly faltaCausaRaiz = computed(
    () =>
      this.verificacaoEncerramento()?.itens.some(
        (item) => item.codigo === 'CAUSA_RAIZ_OU_JUSTIFICATIVA' && !item.ok,
      ) ?? false,
  );

  protected readonly itensEncerramento = computed<ItemVerificacao[]>(() => {
    const itens = this.verificacaoEncerramento()?.itens ?? [];
    const justificativaOk =
      this.justificativaSemCausaRaiz().trim().length >= TAMANHO_MINIMO_JUSTIFICATIVA_ENCERRAMENTO;
    return itens.map((item) =>
      item.codigo === 'CAUSA_RAIZ_OU_JUSTIFICATIVA' && !item.ok && justificativaOk
        ? { ...item, ok: true, pendencia: null }
        : item,
    );
  });

  protected readonly encerramentoLiberado = computed(() => {
    const itens = this.itensEncerramento();
    return itens.length > 0 && itens.every((item) => item.ok);
  });

  protected readonly resolucaoValida = computed(() => {
    const t = this.resolucaoTexto().trim();
    return t.length >= 10 && t.length <= 2000;
  });

  protected readonly erroResolucao = computed(() => {
    if (!this.resolucaoTocou()) return null;
    const t = this.resolucaoTexto().trim();
    if (!t) return 'A descrição da solução é obrigatória.';
    if (t.length < 10) return 'A solução deve conter no mínimo 10 caracteres.';
    if (t.length > 2000) return 'A solução deve conter no máximo 2000 caracteres.';
    return null;
  });
  protected readonly modalEscalarAberto = signal(false);
  protected readonly fornecedorTexto = signal('');
  protected readonly protocoloExternoTexto = signal('');
  protected readonly observacaoFornecedorTexto = signal('');
  protected readonly escalarTocou = signal(false);

  protected readonly escalonamentoAberto = computed(
    () => this.chamado()?.escalonamentos?.find((e) => e.aberto) ?? null,
  );

  protected readonly podeEscalar = computed(() => {
    const c = this.chamado();
    return !!c && c.status === 'EM_ATENDIMENTO' && !!c.responsavel && !this.escalonamentoAberto();
  });

  protected readonly erroFornecedor = computed(() => {
    if (!this.escalarTocou()) return null;
    const t = this.fornecedorTexto().trim();
    if (!t) return 'Informe o fornecedor externo.';
    if (t.length > 120) return 'O fornecedor deve ter no máximo 120 caracteres.';
    return null;
  });

  protected readonly erroObservacaoFornecedor = computed(() => {
    if (!this.escalarTocou()) return null;
    const t = this.observacaoFornecedorTexto().trim();
    if (!t) return 'Descreva o problema para o fornecedor.';
    if (t.length > 1000) return 'A descrição deve ter no máximo 1000 caracteres.';
    return null;
  });

  protected readonly escalonamentoValido = computed(() => {
    const fornecedor = this.fornecedorTexto().trim();
    const observacao = this.observacaoFornecedorTexto().trim();
    return (
      fornecedor.length > 0 &&
      fornecedor.length <= 120 &&
      this.protocoloExternoTexto().trim().length <= 100 &&
      observacao.length > 0 &&
      observacao.length <= 1000
    );
  });

  protected readonly modalRetornoAberto = signal(false);
  protected readonly retornoTexto = signal('');
  protected readonly retornoTocou = signal(false);

  protected readonly retornoValido = computed(() => {
    const t = this.retornoTexto().trim();
    return t.length > 0 && t.length <= 2000;
  });

  protected readonly erroRetorno = computed(() => {
    if (!this.retornoTocou()) return null;
    const t = this.retornoTexto().trim();
    if (!t) return 'Descreva o retorno do fornecedor.';
    if (t.length > 2000) return 'O retorno deve ter no máximo 2000 caracteres.';
    return null;
  });

  // Estados do Registro de Novo Contato / Mensagem (RN16 / HU13)
  protected readonly canaisDisponiveis = CANAIS_ORIGEM;
  protected readonly novoContatoCanal = signal<CanalOrigem>('WHATSAPP');
  protected readonly novoContatoDirecao = signal<DirecaoContato>('RECEBIDO');
  protected readonly novoContatoConteudo = signal('');
  protected readonly novoContatoOutroSolicitante = signal(false);
  protected readonly novoContatoNome = signal('');
  protected readonly novoContatoEmail = signal('');
  protected readonly novoContatoTelefone = signal('');
  protected readonly salvandoContato = signal(false);
  protected readonly erroContato = signal<string | null>(null);

  // Estados do Modal de Mesclagem (HU03)
  protected readonly modalMesclagemAberto = signal(false);
  protected readonly buscaPrincipalCodigo = signal('');
  protected readonly carregandoCandidatosMesclagem = signal(false);
  protected readonly erroBuscaMesclagem = signal<string | null>(null);
  protected readonly candidatosMesclagem = signal<ChamadoResumo[]>([]);
  protected readonly chamadoPrincipalSelecionado = signal<ChamadoResumo | null>(null);

  protected readonly idChamado = signal(this.route.snapshot.paramMap.get('id') ?? '');
  protected readonly usuarioLogado = computed(() => this.authService.usuario());
  protected readonly ehGestorUnidade = computed(
    () => this.usuarioLogado()?.perfil === PERFIL_GESTOR_UNIDADE,
  );
  protected readonly podeOperarChamado = computed(() => !this.ehGestorUnidade());

  constructor() {
    this.route.paramMap?.pipe(takeUntilDestroyed()).subscribe((params) => {
      const novoId = params.get('id') ?? '';
      if (novoId && novoId !== this.idChamado()) {
        this.idChamado.set(novoId);
        this.carregarDetalhes();
      }
    });
  }

  protected readonly podeMesclar = computed(() => {
    const c = this.chamado();
    if (!c) return false;
    const statusPermitidos: StatusChamado[] = [
      'ABERTO',
      'EM_TRIAGEM',
      'EM_ATENDIMENTO',
      'AGUARDANDO',
      'REABERTO',
    ];
    return statusPermitidos.includes(c.status) && !this.aguardandoFornecedor();
  });

  protected readonly ehResponsavelAtual = computed(() => {
    const resp = this.chamado()?.responsavel;
    const u = this.usuarioLogado();
    return !!(resp && u && resp.id === u.id);
  });

  protected readonly chamadoEncerrado = computed(() => {
    const s = this.chamado()?.status;
    return s === 'FECHADO' || s === 'CANCELADO' || s === 'MESCLADO';
  });

  protected readonly proximosStatusDisponiveis = computed<{ valor: StatusChamado; rotulo: string }[]>(() => {
    const s = this.chamado()?.status;
    if (!s) return [];
    let proximos: StatusChamado[] = [];
    switch (s) {
      case 'ABERTO':
        proximos = ['EM_TRIAGEM', 'CANCELADO'];
        break;
      case 'EM_TRIAGEM':
        proximos = ['EM_ATENDIMENTO', 'CANCELADO'];
        break;
      case 'EM_ATENDIMENTO':
        proximos = ['AGUARDANDO'];
        break;
      case 'AGUARDANDO':
        proximos = this.aguardandoFornecedor() ? [] : ['EM_ATENDIMENTO'];
        break;
      case 'REABERTO':
        proximos = ['EM_ATENDIMENTO'];
        break;
      default:
        proximos = [];
    }
    return proximos.map((st) => ({
      valor: st,
      rotulo: this.rotuloStatus(st),
    }));
  });

  ngOnInit(): void {
    this.carregarDetalhes();
  }

  ngOnDestroy(): void {
    Object.values(this.anexosRevelados()).forEach((item) => URL.revokeObjectURL(item.url));
  }

  protected carregarDetalhes(): void {
    const id = this.idChamado();
    if (!id) {
      this.erro.set('Identificador do chamado não fornecido.');
      this.carregando.set(false);
      return;
    }

    this.carregando.set(true);
    this.erro.set(null);

    this.chamadoService
      .buscarPorId(id)
      .pipe(finalize(() => this.carregando.set(false)))
      .subscribe({
        next: (dados) => {
          this.chamado.set(dados);
          this.inicializarMatriz(dados);
          this.carregarAnexos(id);
        },
        error: (err) => {
          const msgApi = extrairMensagensErro(err)[0];
          const msgPadrao = 'Não foi possível carregar os detalhes do chamado.';
          this.erro.set(
            msgApi && msgApi !== 'Ocorreu um erro inesperado. Tente novamente.'
              ? msgApi
              : msgPadrao,
          );
        },
      });
  }

  /** Estado do modal de reatribuição com justificativa obrigatória (HU19 / HU20). */
  protected readonly modalReatribuicaoAberto = signal(false);
  protected readonly justificativaReatribuicao = signal('');
  protected readonly analistasDisponiveis = signal<Analista[]>([]);
  protected readonly carregandoAnalistas = signal(false);
  protected readonly analistaDestinoId = signal('');
  protected readonly exigeJustificativaReatribuicao = computed(() => !!this.chamado()?.responsavel);
  protected readonly justificativaReatribuicaoValida = computed(
    () => !this.exigeJustificativaReatribuicao() || this.justificativaReatribuicao().trim().length >= 15,
  );
  protected readonly podeConfirmarReatribuicao = computed(() => {
    if (!this.justificativaReatribuicaoValida()) return false;
    if (this.ehGestorUnidade()) {
      const escolhido = this.analistaDestinoId();
      return !!escolhido && escolhido !== this.chamado()?.responsavel?.id;
    }
    return true;
  });

  /**
   * Assume a responsabilidade do chamado para o analista logado (HU12 / HU19).
   * Se o chamado já possuir responsável, abre o modal exigindo justificativa (mín. 15 caracteres).
   */
  protected assumirChamado(): void {
    const u = this.usuarioLogado();
    if (!u) {
      this.toast.erro('Você precisa estar autenticado para assumir um chamado.');
      return;
    }

    if (this.chamado()?.responsavel) {
      this.justificativaReatribuicao.set('');
      this.modalReatribuicaoAberto.set(true);
      return;
    }

    this.executarAtribuicao(u.id, null);
  }

  /** Abre o modal para o Gestor de Unidade atribuir ou reatribuir o chamado a um analista ativo (HU20). */
  protected abrirModalReatribuicaoGestor(): void {
    this.justificativaReatribuicao.set('');
    this.analistaDestinoId.set('');
    this.modalReatribuicaoAberto.set(true);
    this.carregandoAnalistas.set(true);
    this.analistaService
      .listar(true)
      .pipe(finalize(() => this.carregandoAnalistas.set(false)))
      .subscribe({
        next: (lista) => {
          const atualId = this.chamado()?.responsavel?.id;
          const elegiveis = lista.filter((a) => a.id !== atualId);
          this.analistasDisponiveis.set(elegiveis);
          if (elegiveis.length > 0) {
            this.analistaDestinoId.set(elegiveis[0].id);
          }
        },
        error: () => {
          this.analistasDisponiveis.set([]);
          this.toast.erro('Não foi possível carregar os analistas ativos.');
        },
      });
  }

  protected fecharModalReatribuicao(): void {
    this.modalReatribuicaoAberto.set(false);
    this.justificativaReatribuicao.set('');
    this.analistaDestinoId.set('');
  }

  protected confirmarReatribuicao(): void {
    if (!this.justificativaReatribuicaoValida()) {
      this.toast.erro('Informe uma justificativa com no mínimo 15 caracteres para reatribuir o chamado.');
      return;
    }
    const responsavelId = this.ehGestorUnidade() ? this.analistaDestinoId() : this.usuarioLogado()?.id;
    if (!responsavelId) {
      this.toast.erro('Selecione o analista de destino para realizar a atribuição.');
      return;
    }
    const justificativa = this.exigeJustificativaReatribuicao()
      ? this.justificativaReatribuicao().trim()
      : null;
    this.executarAtribuicao(responsavelId, justificativa);
  }

  private executarAtribuicao(responsavelId: string, justificativa: string | null): void {
    const id = this.idChamado();
    if (!responsavelId || !id) return;

    const versao = this.chamado()?.versao ?? null;
    this.salvando.set(true);
    const chamada =
      justificativa !== null || versao !== null
        ? this.chamadoService.atribuirResponsavel(id, responsavelId, justificativa, versao)
        : this.chamadoService.atribuirResponsavel(id, responsavelId);

    chamada
      .pipe(finalize(() => this.salvando.set(false)))
      .subscribe({
        next: (dadosAtualizados) => {
          this.chamado.set(dadosAtualizados);
          this.modalReatribuicaoAberto.set(false);
          this.justificativaReatribuicao.set('');
          this.analistaDestinoId.set('');
          this.toast.sucesso(
            this.ehGestorUnidade()
              ? 'Chamado reatribuído com sucesso!'
              : justificativa
                ? 'Chamado reatribuído para você com sucesso!'
                : 'Você assumiu o chamado com sucesso!',
          );
        },
        error: (err) => {
          const msgApi = extrairMensagensErro(err)[0] ?? 'Erro ao assumir o chamado.';
          this.toast.erro(msgApi);
          if (err?.status === 409) {
            this.modalReatribuicaoAberto.set(false);
            this.justificativaReatribuicao.set('');
            this.carregarDetalhes();
          }
        },
      });
  }

  /**
   * Abre o modal para transição de status (HU12).
   */
  protected abrirModalStatus(): void {
    const opcoes = this.proximosStatusDisponiveis();
    if (opcoes.length === 0) {
      this.toast.info('Não há alterações de status disponíveis para o estado atual deste chamado.');
      return;
    }

    this.statusSelecionado.set(opcoes[0].valor);
    this.motivoEsperaSelecionado.set('SOLICITANTE');
    this.motivoCancelamentoTexto.set('');
    this.modalStatusAberto.set(true);
  }

  /**
   * Abre o modal com foco direto no cancelamento do chamado (HU12).
   */
  protected abrirModalCancelamento(): void {
    if (this.chamadoEncerrado()) {
      this.toast.info('Este chamado já se encontra encerrado.');
      return;
    }
    const statusAtual = this.chamado()?.status;
    if (statusAtual !== 'ABERTO' && statusAtual !== 'EM_TRIAGEM') {
      this.toast.info(
        `O cancelamento direto não está disponível para chamados com status "${this.rotuloStatus(statusAtual!)}".`,
      );
      return;
    }
    this.statusSelecionado.set('CANCELADO');
    this.motivoCancelamentoTexto.set('');
    this.modalStatusAberto.set(true);
  }

  // Métodos de Registro de Novo Contato / Mensagem (RN16 / HU13)
  protected selecionarCanalContato(canal: CanalOrigem): void {
    this.novoContatoCanal.set(canal);
  }

  protected selecionarDirecaoContato(direcao: DirecaoContato): void {
    this.novoContatoDirecao.set(direcao);
  }

  protected alternarOutroSolicitante(): void {
    this.novoContatoOutroSolicitante.update((v) => !v);
  }

  protected atualizarConteudoContato(texto: string): void {
    this.novoContatoConteudo.set(texto);
    if (this.erroContato()) {
      this.erroContato.set(null);
    }
  }

  protected atualizarNomeContato(texto: string): void {
    this.novoContatoNome.set(texto);
  }

  protected atualizarEmailContato(texto: string): void {
    this.novoContatoEmail.set(texto);
  }

  protected atualizarTelefoneContato(texto: string): void {
    this.novoContatoTelefone.set(texto);
  }

  protected limparFormularioContato(): void {
    this.novoContatoCanal.set('WHATSAPP');
    this.novoContatoDirecao.set('RECEBIDO');
    this.novoContatoConteudo.set('');
    this.novoContatoOutroSolicitante.set(false);
    this.novoContatoNome.set('');
    this.novoContatoEmail.set('');
    this.novoContatoTelefone.set('');
    this.erroContato.set(null);
  }

  protected registrarNovoContato(): void {
    if (this.chamadoEncerrado()) {
      this.toast.info('Não é possível registrar contatos em um chamado encerrado.');
      return;
    }

    const id = this.idChamado();
    if (!id) return;

    const conteudoLimpo = this.novoContatoConteudo().trim();
    if (!conteudoLimpo) {
      this.erroContato.set('Informe o conteúdo da mensagem ou relato do contato.');
      this.toast.erro('Informe o conteúdo da mensagem ou relato do contato.');
      return;
    }

    if (conteudoLimpo.length > 2000) {
      this.erroContato.set('O relato deve ter no máximo 2000 caracteres.');
      this.toast.erro('O relato deve ter no máximo 2000 caracteres.');
      return;
    }

    const payload: RegistroContatoRequest = {
      canal: this.novoContatoCanal(),
      direcao: this.novoContatoDirecao(),
      conteudo: conteudoLimpo,
    };

    if (this.novoContatoOutroSolicitante()) {
      const email = this.novoContatoEmail().trim();
      const telefone = this.novoContatoTelefone().trim();
      const problema = !emailValido(email)
        ? 'Informe um e-mail válido do interlocutor.'
        : telefone && !telefoneValido(telefone)
          ? 'Informe o telefone do interlocutor com DDD (10 a 13 dígitos).'
          : null;
      if (problema) {
        this.erroContato.set(problema);
        this.toast.erro(problema);
        return;
      }
      payload.solicitante = {
        nome: this.novoContatoNome().trim() || undefined,
        email: normalizarEmail(email),
        ...(telefone ? { telefone: normalizarTelefone(telefone) } : {}),
      };
    }

    this.salvandoContato.set(true);
    this.erroContato.set(null);

    this.chamadoService
      .registrarContato(id, payload)
      .pipe(finalize(() => this.salvandoContato.set(false)))
      .subscribe({
        next: (dadosAtualizados) => {
          this.chamado.set(dadosAtualizados);
          this.toast.sucesso('Mensagem registrada com sucesso na timeline do chamado!');
          this.limparFormularioContato();
        },
        error: (err) => {
          const msgApi = extrairMensagensErro(err)[0] ?? 'Erro ao registrar contato.';
          this.erroContato.set(msgApi);
          this.toast.erro(msgApi);
        },
      });
  }

  protected fecharModalStatus(): void {
    this.modalStatusAberto.set(false);
  }

  protected selecionarStatus(status: StatusChamado): void {
    this.statusSelecionado.set(status);
  }

  protected selecionarMotivoEspera(motivo: MotivoEspera): void {
    this.motivoEsperaSelecionado.set(motivo);
  }

  protected atualizarMotivoCancelamento(texto: string): void {
    this.motivoCancelamentoTexto.set(texto);
  }

  /**
   * Confirma a transição de status via PATCH /chamados/{id}/status (HU12).
   */
  protected confirmarAlteracaoStatus(): void {
    const novoStatus = this.statusSelecionado();
    if (!novoStatus) return;

    const id = this.idChamado();
    if (!id) return;

    if (novoStatus === 'EM_ATENDIMENTO' && this.chamado()?.status === 'EM_TRIAGEM' && !this.chamado()?.responsavel) {
      this.toast.erro('Atribua um responsável antes de iniciar o atendimento.');
      return;
    }

    if (novoStatus === 'CANCELADO' && !this.motivoCancelamentoTexto().trim()) {
      this.toast.erro('Informe uma justificativa para o cancelamento.');
      return;
    }

    const motivo = novoStatus === 'AGUARDANDO' ? this.motivoEsperaSelecionado() : null;
    const cancelamento = novoStatus === 'CANCELADO' ? this.motivoCancelamentoTexto().trim() : null;

    const payload: StatusRequest = {
      status: novoStatus,
      motivo_espera: motivo,
      motivoEspera: motivo,
      motivo_cancelamento: cancelamento,
      motivoCancelamento: cancelamento,
    };

    this.salvando.set(true);
    this.chamadoService
      .alterarStatus(id, payload)
      .pipe(finalize(() => this.salvando.set(false)))
      .subscribe({
        next: (dadosAtualizados) => {
          this.chamado.set(dadosAtualizados);
          this.toast.sucesso(`Status alterado para "${this.rotuloStatus(novoStatus)}" com sucesso!`);
          this.fecharModalStatus();
        },
        error: (err) => {
          const msgApi = extrairMensagensErro(err)[0] ?? 'Erro ao atualizar status.';
          this.toast.erro(msgApi);
        },
      });
  }

  /**
   * Abre o modal de resolução do chamado (HU06).
   */
  protected abrirModalResolucao(): void {
    if (!this.podeResolver()) {
      this.toast.info('Para resolver o chamado, ele deve estar Em Atendimento ou Aguardando.');
      return;
    }
    this.resolucaoTexto.set('');
    this.causaRaizTexto.set('');
    this.possivelRecorrenciaCheck.set(false);
    this.resolucaoTocou.set(false);
    this.modalResolucaoAberto.set(true);
  }

  protected fecharModalResolucao(): void {
    this.modalResolucaoAberto.set(false);
  }

  protected atualizarResolucaoTexto(valor: string): void {
    this.resolucaoTexto.set(valor);
    this.resolucaoTocou.set(true);
  }

  protected atualizarCausaRaizTexto(valor: string): void {
    this.causaRaizTexto.set(valor);
  }

  protected selecionarSugestaoCausaRaiz(sugestao: string): void {
    this.causaRaizTexto.set(sugestao);
  }

  protected alternarPossivelRecorrencia(checked: boolean): void {
    this.possivelRecorrenciaCheck.set(checked);
  }

  /**
   * Confirma a resolução do chamado via PATCH /chamados/{id}/resolucao (HU06).
   */
  protected confirmarResolucao(): void {
    this.resolucaoTocou.set(true);
    if (!this.resolucaoValida()) {
      this.toast.erro('Preencha a descrição da solução detalhadamente (mínimo 10 caracteres).');
      return;
    }

    const id = this.idChamado();
    if (!id) return;

    const payload: ResolucaoRequest = {
      resolucao: this.resolucaoTexto().trim(),
      causa_raiz: this.causaRaizTexto().trim() || null,
      causaRaiz: this.causaRaizTexto().trim() || null,
      possivel_recorrencia: this.possivelRecorrenciaCheck(),
      possivelRecorrencia: this.possivelRecorrenciaCheck(),
    };

    this.salvando.set(true);
    this.chamadoService
      .resolver(id, payload)
      .pipe(finalize(() => this.salvando.set(false)))
      .subscribe({
        next: (dadosAtualizados) => {
          this.chamado.set(dadosAtualizados);
          this.toast.sucesso('Chamado resolvido com sucesso!');
          this.fecharModalResolucao();
        },
        error: (err) => {
          const msgApi = extrairMensagensErro(err)[0] ?? 'Erro ao resolver chamado.';
          this.toast.erro(msgApi);
        },
      });
  }

  protected abrirModalEscalar(): void {
    if (!this.podeEscalar()) {
      this.toast.info('Só é possível escalar um chamado Em Atendimento, com responsável e sem escalonamento em aberto.');
      return;
    }
    this.fornecedorTexto.set('');
    this.protocoloExternoTexto.set('');
    this.observacaoFornecedorTexto.set('');
    this.escalarTocou.set(false);
    this.modalEscalarAberto.set(true);
  }

  protected fecharModalEscalar(): void {
    this.modalEscalarAberto.set(false);
  }

  protected atualizarFornecedor(valor: string): void {
    this.fornecedorTexto.set(valor);
  }

  protected atualizarProtocoloExterno(valor: string): void {
    this.protocoloExternoTexto.set(valor);
  }

  protected atualizarObservacaoFornecedor(valor: string): void {
    this.observacaoFornecedorTexto.set(valor);
  }

  protected confirmarEscalonamento(): void {
    this.escalarTocou.set(true);
    if (!this.escalonamentoValido()) {
      this.toast.erro('Preencha o fornecedor e a descrição para o fornecedor.');
      return;
    }

    const id = this.idChamado();
    if (!id) return;

    const payload: EscalonamentoRequest = {
      fornecedor: this.fornecedorTexto().trim(),
      observacao: this.observacaoFornecedorTexto().trim(),
    };
    const protocolo = this.protocoloExternoTexto().trim();
    if (protocolo) {
      payload.protocolo_externo = protocolo;
    }

    this.salvando.set(true);
    this.chamadoService
      .escalar(id, payload)
      .pipe(finalize(() => this.salvando.set(false)))
      .subscribe({
        next: (dadosAtualizados) => {
          this.chamado.set(dadosAtualizados);
          this.toast.sucesso(`Chamado escalado para ${payload.fornecedor}.`);
          this.fecharModalEscalar();
        },
        error: (err) => {
          const msgApi = extrairMensagensErro(err)[0] ?? 'Erro ao escalar o chamado.';
          this.toast.erro(msgApi);
        },
      });
  }

  protected abrirModalRetorno(): void {
    if (!this.escalonamentoAberto()) {
      this.toast.info('Este chamado não tem escalonamento aguardando retorno.');
      return;
    }
    this.retornoTexto.set('');
    this.retornoTocou.set(false);
    this.modalRetornoAberto.set(true);
  }

  protected fecharModalRetorno(): void {
    this.modalRetornoAberto.set(false);
  }

  protected atualizarRetornoTexto(valor: string): void {
    this.retornoTexto.set(valor);
    this.retornoTocou.set(true);
  }

  protected confirmarRetorno(): void {
    this.retornoTocou.set(true);
    if (!this.retornoValido()) {
      this.toast.erro('Descreva o retorno do fornecedor.');
      return;
    }

    const id = this.idChamado();
    const escalonamento = this.escalonamentoAberto();
    if (!id || !escalonamento) return;

    const payload: RetornoFornecedorRequest = { retorno: this.retornoTexto().trim() };

    this.salvando.set(true);
    this.chamadoService
      .registrarRetornoFornecedor(id, escalonamento.id, payload)
      .pipe(finalize(() => this.salvando.set(false)))
      .subscribe({
        next: (dadosAtualizados) => {
          this.chamado.set(dadosAtualizados);
          this.toast.sucesso('Retorno do fornecedor registrado. O chamado voltou para Em Atendimento.');
          this.fecharModalRetorno();
        },
        error: (err) => {
          const msgApi = extrairMensagensErro(err)[0] ?? 'Erro ao registrar o retorno do fornecedor.';
          this.toast.erro(msgApi);
        },
      });
  }

  protected abrirModalEncerramento(): void {
    const id = this.idChamado();
    if (!id || !this.podeEncerrar()) return;

    this.verificacaoEncerramento.set(null);
    this.justificativaSemCausaRaiz.set('');
    this.errosEncerramento.set([]);
    this.modalEncerramentoAberto.set(true);
    this.carregandoVerificacao.set(true);
    this.chamadoService
      .verificarEncerramento(id)
      .pipe(finalize(() => this.carregandoVerificacao.set(false)))
      .subscribe({
        next: (verificacao) => this.verificacaoEncerramento.set(verificacao),
        error: (err) => this.errosEncerramento.set(extrairMensagensErro(err)),
      });
  }

  protected fecharModalEncerramento(): void {
    this.modalEncerramentoAberto.set(false);
  }

  protected confirmarEncerramento(): void {
    const id = this.idChamado();
    if (!id || !this.encerramentoLiberado()) return;

    const payload: FechamentoRequest = this.faltaCausaRaiz()
      ? { justificativa_sem_causa_raiz: this.justificativaSemCausaRaiz().trim() }
      : {};

    this.salvando.set(true);
    this.errosEncerramento.set([]);
    this.chamadoService
      .fechar(id, payload)
      .pipe(finalize(() => this.salvando.set(false)))
      .subscribe({
        next: (dadosAtualizados) => {
          this.chamado.set(dadosAtualizados);
          this.toast.sucesso('Chamado encerrado.');
          this.fecharModalEncerramento();
        },
        error: (err) => this.errosEncerramento.set(extrairMensagensErro(err)),
      });
  }

  protected acaoNaoDisponivel(acao: string, leva: string): void {
    this.toast.info(`Ação "${acao}" planejada para a ${leva}.`);
  }

  // Métodos de Mesclagem de Chamado Duplicado (HU03 / RN17)
  protected abrirModalMesclagem(): void {
    if (!this.podeMesclar()) {
      this.toast.info('Este chamado não pode ser mesclado no estado atual.');
      return;
    }
    this.buscaPrincipalCodigo.set('');
    this.chamadoPrincipalSelecionado.set(null);
    this.erroBuscaMesclagem.set(null);
    this.modalMesclagemAberto.set(true);
    this.buscarCandidatosMesclagem();
  }

  protected fecharModalMesclagem(): void {
    this.modalMesclagemAberto.set(false);
  }

  protected atualizarBuscaPrincipal(codigo: string): void {
    this.buscaPrincipalCodigo.set(codigo);
  }

  protected buscarCandidatosMesclagem(): void {
    const idAtual = this.idChamado();
    const codigo = this.buscaPrincipalCodigo().trim();
    const filtros = codigo ? { codigo } : {};

    this.carregandoCandidatosMesclagem.set(true);
    this.erroBuscaMesclagem.set(null);

    this.chamadoService
      .listar(filtros, 0, 15)
      .pipe(finalize(() => this.carregandoCandidatosMesclagem.set(false)))
      .subscribe({
        next: (pagina) => {
          const elegiveis = pagina.itens.filter(
            (c) =>
              c.id !== idAtual &&
              c.status !== 'FECHADO' &&
              c.status !== 'CANCELADO' &&
              c.status !== 'MESCLADO',
          );
          this.candidatosMesclagem.set(elegiveis);
          if (elegiveis.length === 1 && codigo) {
            this.chamadoPrincipalSelecionado.set(elegiveis[0]);
          }
        },
        error: (err) => {
          const msgApi = extrairMensagensErro(err)[0] ?? 'Erro ao buscar chamados elegíveis.';
          this.erroBuscaMesclagem.set(msgApi);
        },
      });
  }

  protected selecionarPrincipalParaMesclagem(candidato: ChamadoResumo): void {
    this.chamadoPrincipalSelecionado.set(candidato);
  }

  protected confirmarMesclagem(): void {
    const id = this.idChamado();
    const principal = this.chamadoPrincipalSelecionado();
    if (!id || !principal) {
      this.toast.erro('Selecione o chamado principal para concluir a mesclagem.');
      return;
    }

    this.salvando.set(true);
    this.chamadoService
      .mesclar(id, principal.id)
      .pipe(finalize(() => this.salvando.set(false)))
      .subscribe({
        next: (dadosAtualizados) => {
          this.chamado.set(dadosAtualizados);
          this.fecharModalMesclagem();
          this.toast.sucesso(`Chamado mesclado ao principal ${principal.codigo} com sucesso!`);
        },
        error: (err) => {
          const msgApi = extrairMensagensErro(err)[0] ?? 'Erro ao mesclar o chamado.';
          this.toast.erro(msgApi);
        },
      });
  }

  protected rotuloStatus(status: StatusChamado): string {
    const rotulos: Record<StatusChamado, string> = {
      ABERTO: 'Aberto',
      EM_TRIAGEM: 'Em Triagem',
      EM_ATENDIMENTO: 'Em Atendimento',
      AGUARDANDO: 'Aguardando',
      RESOLVIDO: 'Resolvido',
      REABERTO: 'Reaberto',
      FECHADO: 'Fechado',
      CANCELADO: 'Cancelado',
      MESCLADO: 'Mesclado',
    };
    return rotulos[status] ?? status;
  }

  protected estiloStatus(status: StatusChamado): string {
    const estilos: Record<StatusChamado, string> = {
      ABERTO: 'bg-[#ff6a3d]/10 text-[#ff6a3d] border-[#ff6a3d]/20',
      EM_TRIAGEM: 'bg-[#14b8a6]/10 text-[#14b8a6] border-[#14b8a6]/20',
      EM_ATENDIMENTO: 'bg-[#0ea5e9]/10 text-[#0ea5e9] border-[#0ea5e9]/20',
      AGUARDANDO: 'bg-[#f0a202]/10 text-[#f0a202] border-[#f0a202]/20',
      RESOLVIDO: 'bg-[#22c55e]/10 text-[#22c55e] border-[#22c55e]/20',
      REABERTO: 'bg-[#e5484d]/10 text-[#e5484d] border-[#e5484d]/20',
      FECHADO: 'bg-[#64748b]/10 text-[#64748b] border-[#64748b]/20',
      CANCELADO: 'bg-[#94a3b8]/15 text-[#64748b] border-[#94a3b8]/30',
      MESCLADO: 'bg-[#8b5cf6]/10 text-[#8b5cf6] border-[#8b5cf6]/20',
    };
    return estilos[status] ?? 'bg-[#e2e5ec] text-[#363b47] border-transparent';
  }

  protected rotuloMotivoEspera(motivo: MotivoEspera): string {
    const rotulos: Record<MotivoEspera, string> = {
      FORNECEDOR: 'Fornecedor externo',
      SOLICITANTE: 'Solicitante',
      PECA_EQUIPAMENTO: 'Peça ou equipamento',
    };
    return rotulos[motivo] ?? motivo;
  }

  protected rotuloDirecaoContato(direcao: DirecaoContato): string {
    return direcao === 'ENVIADO' ? 'Enviado pelo suporte' : 'Recebido do solicitante';
  }

  protected rotuloPrioridade(prioridade: PrioridadeChamado): string {
    const rotulos: Record<PrioridadeChamado, string> = {
      ALTA: 'Alta · P1',
      MEDIA: 'Média · P2',
      BAIXA: 'Baixa · P3',
    };
    return rotulos[prioridade] ?? prioridade;
  }

  protected estiloPrioridade(prioridade: PrioridadeChamado): string {
    const estilos: Record<PrioridadeChamado, string> = {
      ALTA: 'bg-[#dc2626] text-white',
      MEDIA: 'bg-[#f59e0b] text-white',
      BAIXA: 'bg-[#94a3b8] text-white',
    };
    return estilos[prioridade] ?? 'bg-[#64748b] text-white';
  }

  protected rotuloCanal(canal: CanalOrigem): string {
    const rotulos: Record<CanalOrigem, string> = {
      LIGACAO: 'Ligação',
      WHATSAPP: 'WhatsApp',
      EMAIL: 'E-mail',
      PRESENCIAL: 'Presencial',
      PORTAL: 'Portal Web',
    };
    return rotulos[canal] ?? canal;
  }

  protected rotuloTipoContato(contato: string): string {
    return contato?.includes('@') ? 'E-mail' : 'Telefone';
  }

  protected iniciais(nome: string): string {
    return nome
      .split(' ')
      .filter(Boolean)
      .map((p) => p[0])
      .slice(0, 2)
      .join('')
      .toUpperCase();
  }

  protected selecionarSeveridade(valor: number): void {
    this.severidade.set(valor);
    if (this.prioridadeManual() === this.prioridadeSugerida()) {
      this.prioridadeManual.set(null);
    }
  }

  protected selecionarUrgencia(valor: number): void {
    this.urgencia.set(valor);
    if (this.prioridadeManual() === this.prioridadeSugerida()) {
      this.prioridadeManual.set(null);
    }
  }

  protected selecionarImpacto(valor: number): void {
    this.impacto.set(valor);
    if (this.prioridadeManual() === this.prioridadeSugerida()) {
      this.prioridadeManual.set(null);
    }
  }

  protected selecionarPrioridadeFinal(prio: PrioridadeChamado): void {
    if (prio === this.prioridadeSugerida()) {
      this.prioridadeManual.set(null);
    } else {
      this.prioridadeManual.set(prio);
    }
  }

  protected abrirModalPrioridade(): void {
    if (this.chamadoEncerrado()) return;
    const c = this.chamado();
    if (c) this.inicializarMatriz(c);
    this.modalPrioridadeAberto.set(true);
  }

  protected fecharModalPrioridade(): void {
    this.modalPrioridadeAberto.set(false);
  }

  protected inicializarMatriz(dados: ChamadoDetalhe): void {
    if (dados.severidade) this.severidade.set(dados.severidade);
    if (dados.urgencia) this.urgencia.set(dados.urgencia);
    if (dados.impacto_operacional) this.impacto.set(dados.impacto_operacional);

    if (
      dados.prioridade_final &&
      dados.prioridade_sugerida &&
      dados.prioridade_final !== dados.prioridade_sugerida
    ) {
      this.prioridadeManual.set(dados.prioridade_final);
      this.justificativaPrioridade.set(dados.justificativa_prioridade ?? '');
    } else {
      this.prioridadeManual.set(null);
      this.justificativaPrioridade.set(dados.justificativa_prioridade ?? '');
    }
  }

  protected salvarTriagemPrioridade(): void {
    const id = this.idChamado();
    if (!id || this.chamadoEncerrado()) return;

    if (this.temDivergencia() && !this.justificativaValida()) {
      this.toast.erro('Informe uma justificativa de no mínimo 10 caracteres para a divergência de prioridade.');
      return;
    }

    this.salvandoPrioridade.set(true);
    const payload: PrioridadeRequest = {
      severidade: this.severidade(),
      urgencia: this.urgencia(),
      impacto_operacional: this.impacto(),
      prioridade_final: this.prioridadeFinalEfetiva(),
      justificativa_prioridade: this.temDivergencia() ? this.justificativaPrioridade().trim() : null,
    };

    this.chamadoService
      .definirPrioridade(id, payload)
      .pipe(finalize(() => this.salvandoPrioridade.set(false)))
      .subscribe({
        next: (dados) => {
          this.chamado.set(dados);
          this.inicializarMatriz(dados);
          this.fecharModalPrioridade();
          this.toast.sucesso('Triagem e prioridade salvas com sucesso!');
        },
        error: (err) => {
          const msg = extrairMensagensErro(err)[0] ?? 'Erro ao salvar prioridade.';
          this.toast.erro(msg);
        },
      });
  }

  // ==================== Anexos / Evidências (HU21 / RN06 / M12) ====================

  protected carregarAnexos(chamadoId: string): void {
    this.chamadoService.listarAnexos(chamadoId).subscribe({
      next: (lista) => this.anexosChamado.set(lista),
      error: () => this.anexosChamado.set([]),
    });
  }

  protected formatarTamanhoBytes(bytes: number): string {
    if (bytes < 1024 * 1024) return `${Math.max(1, Math.round(bytes / 1024))} KB`;
    return `${(bytes / (1024 * 1024)).toFixed(1).replace('.', ',')} MB`;
  }

  protected ehImagemAnexo(mimeType: string): boolean {
    return mimeType.startsWith('image/');
  }

  protected solicitarVisualizacaoAnexo(anexo: AnexoApiResponse): void {
    if (!this.podeVisualizarAnexos()) {
      this.toast.erro(
        'Acesso negado (RN06): apenas analistas de suporte e o solicitante autor podem visualizar evidências.',
      );
      return;
    }
    this.anexoParaConfirmar.set(anexo);
  }

  protected cancelarVisualizacaoAnexo(): void {
    this.anexoParaConfirmar.set(null);
  }

  protected confirmarVisualizacaoAnexo(): void {
    const anexo = this.anexoParaConfirmar();
    if (!anexo) return;

    this.carregandoAnexoId.set(anexo.id);
    this.anexoParaConfirmar.set(null);

    this.chamadoService
      .obterConteudoAnexo(anexo.id)
      .pipe(finalize(() => this.carregandoAnexoId.set(null)))
      .subscribe({
        next: (blob) => {
          const url = URL.createObjectURL(blob);
          if (this.ehImagemAnexo(anexo.mime_type)) {
            this.anexosRevelados.update((atual) => {
              const anterior = atual[anexo.id];
              if (anterior) URL.revokeObjectURL(anterior.url);
              return { ...atual, [anexo.id]: { url, mimeType: anexo.mime_type, nome: anexo.nome_original } };
            });
          } else {
            const link = document.createElement('a');
            link.href = url;
            link.download = anexo.nome_original;
            link.click();
            setTimeout(() => URL.revokeObjectURL(url), 10_000);
          }
          this.toast.sucesso('Visualização auditada (ANEXO_VISUALIZADO) registrada no histórico.');
          this.carregarDetalhes();
        },
        error: (err) => {
          if (err?.status === 403) {
            this.toast.erro(
              'Acesso negado (RN06): seu perfil não tem permissão para visualizar ou baixar anexos.',
            );
          } else {
            const msg = extrairMensagensErro(err)[0] ?? 'Não foi possível carregar a evidência.';
            this.toast.erro(msg);
          }
        },
      });
  }

  protected ocultarAnexoRevelado(anexoId: string): void {
    this.anexosRevelados.update((atual) => {
      const alvo = atual[anexoId];
      if (alvo) URL.revokeObjectURL(alvo.url);
      const copia = { ...atual };
      delete copia[anexoId];
      return copia;
    });
  }

  protected aoAnexarNoDetalhe(evento: Event): void {
    const input = evento.target as HTMLInputElement;
    const arquivo = input.files?.[0];
    input.value = '';
    const chamadoId = this.idChamado();
    if (!arquivo || !chamadoId) return;

    if (arquivo.size > 5 * 1024 * 1024) {
      this.toast.erro(`"${arquivo.name}" ultrapassa o limite máximo de 5 MB.`);
      return;
    }

    this.enviandoAnexo.set(true);
    this.chamadoService
      .uploadAnexo(chamadoId, arquivo)
      .pipe(finalize(() => this.enviandoAnexo.set(false)))
      .subscribe({
        next: (salvo) => {
          this.anexosChamado.update((lista) => [...lista, salvo]);
          this.toast.sucesso(`Anexo "${salvo.nome_original}" enviado com sucesso.`);
        },
        error: (err) => {
          const msg = extrairMensagensErro(err)[0] ?? 'Arquivo rejeitado pela validação de segurança.';
          this.toast.erro(msg);
        },
      });
  }

  // ==================== Chat com o Solicitante (HU18) ====================

  protected enviarMensagemPeloChat(evento: { conteudo: string; interna: boolean }): void {
    const id = this.idChamado();
    if (!id || this.chamadoEncerrado()) return;

    this.enviandoChat.set(true);
    this.chamadoService
      .registrarContato(id, {
        canal: 'PORTAL',
        direcao: 'ENVIADO',
        conteudo: evento.conteudo,
        interna: evento.interna,
      })
      .pipe(finalize(() => this.enviandoChat.set(false)))
      .subscribe({
        next: (dados) => {
          this.chamado.set(dados);
          this.toast.sucesso(
            evento.interna
              ? 'Nota interna salva (visível apenas para a TI).'
              : 'Mensagem enviada ao solicitante via Portal Web.',
          );
        },
        error: (err) => {
          const msg = extrairMensagensErro(err)[0] ?? 'Erro ao enviar mensagem.';
          this.toast.erro(msg);
        },
      });
  }

  protected recarregarChatSilencioso(): void {
    const id = this.idChamado();
    if (!id) return;
    this.chamadoService.buscarPorId(id).subscribe({
      next: (dados) => {
        this.chamado.set(dados);
      },
    });
  }
}
