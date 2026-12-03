import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Subject, Subscription, debounceTime, distinctUntilChanged, finalize } from 'rxjs';
import { PERFIL_GESTOR_UNIDADE } from '../../../core/config/perfis';
import { AuthService } from '../../../core/services/auth.service';
import { ChamadoService } from '../../../core/services/chamado.service';
import { SlaService } from '../../../core/services/sla.service';
import { UnidadeService } from '../../../core/services/unidade.service';
import { CustomDropdown } from '../../../shared/components/custom-dropdown/custom-dropdown';
import { InfoTooltip } from '../../../shared/components/info-tooltip/info-tooltip';
import {
  CANAIS_ORIGEM,
  CanalOrigem,
  ChamadoResumo,
  FilaChamados as PaginaFila,
  FiltrosFila,
  OrdenacaoFila,
  PRIORIDADES_CHAMADO,
  PrioridadeChamado,
  STATUS_CHAMADO,
  SituacaoSla,
  SlaChamado,
  StatusChamado,
  TAMANHO_PAGINA_FILA,
} from '../../../shared/models/chamado.model';
import { extrairMensagensErro } from '../../../shared/utils/api-error';
import { DatePipe } from '@angular/common';

const SEM_PRIORIDADE = 'SEM_PRIORIDADE';
/** Quantos botões de página aparecem ao redor da página atual. */
const PAGINAS_VISIVEIS = 5;

type FiltroPrioridade = PrioridadeChamado | typeof SEM_PRIORIDADE | '';

interface Indicador {
  id: string;
  rotulo: string;
  /** Nulo quando o dado ainda não existe (ex.: estourados depende do cálculo de SLA). */
  valor: number | null;
  corPonto: string;
  dica?: string;
}

const ESTILO_STATUS: Record<StatusChamado, string> = {
  ABERTO: 'bg-[#ff6a3d]/10 text-[#ff6a3d]',
  EM_TRIAGEM: 'bg-[#14b8a6]/10 text-[#14b8a6]',
  EM_ATENDIMENTO: 'bg-[#0ea5e9]/10 text-[#0ea5e9]',
  AGUARDANDO: 'bg-[#f0a202]/10 text-[#f0a202]',
  RESOLVIDO: 'bg-[#22c55e]/10 text-[#22c55e]',
  REABERTO: 'bg-[#e5484d]/10 text-[#e5484d]',
  FECHADO: 'bg-[#64748b]/10 text-[#64748b]',
  CANCELADO: 'bg-[#94a3b8]/15 text-[#64748b]',
  MESCLADO: 'bg-[#8b5cf6]/10 text-[#8b5cf6]',
};

const ESTILO_PRIORIDADE: Record<PrioridadeChamado, string> = {
  ALTA: 'bg-[#dc2626] text-white',
  MEDIA: 'bg-[#f59e0b] text-white',
  BAIXA: 'bg-[#94a3b8] text-white',
};

const ESTILO_SLA: Record<SituacaoSla, { texto: string; barra: string }> = {
  TRIAGEM: { texto: 'text-[#363b47]', barra: 'bg-[#14b8a6]' },
  DENTRO_DA_META: { texto: 'text-[#14161b]', barra: 'bg-[#22c55e]' },
  EM_RISCO: { texto: 'text-[#f59e0b]', barra: 'bg-[#f59e0b]' },
  ESTOURADO: { texto: 'text-[#dc2626]', barra: 'bg-[#dc2626]' },
  PAUSADO: { texto: 'text-[#6b7280]', barra: 'bg-[#9aa2b1]' },
  CUMPRIDO: { texto: 'text-[#14161b]', barra: 'bg-[#22c55e]' },
  CANCELADO: { texto: 'text-[#64748b]', barra: '' },
  INCORPORADO: { texto: 'text-[#6b7280]', barra: '' },
};

@Component({
  selector: 'app-fila-chamados',
  imports: [RouterLink, CustomDropdown, InfoTooltip, DatePipe],
  templateUrl: './fila-chamados.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
/**
 * Fila de chamados (HU14). Filtros, busca e paginação são feitos pelo servidor (GET /chamados):
 * mudar um filtro recarrega a página 1 mantendo os demais; trocar de página mantém os filtros.
 */
export class FilaChamados implements OnInit {
  private readonly authService = inject(AuthService);
  private readonly chamadoService = inject(ChamadoService);
  private readonly unidadeService = inject(UnidadeService);
  private readonly slaService = inject(SlaService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  protected readonly ehGestorUnidade = computed(
    () => this.authService.usuario()?.perfil === PERFIL_GESTOR_UNIDADE,
  );
  protected readonly unidadesGestor = computed(
    () => this.authService.usuario()?.unidades ?? [],
  );
  protected readonly unidadeFixaGestor = computed(() =>
    this.ehGestorUnidade() && this.unidadesGestor().length > 0 ? this.unidadesGestor()[0] : null,
  );
  private requisicao?: Subscription;
  /** A busca do cabeçalho só recarrega depois do primeiro carregamento (ngOnInit). */
  private iniciado = false;
  private ultimoQueryBusca: string | null = null;
  private readonly buscaDigitada$ = new Subject<string>();

  protected readonly canais = CANAIS_ORIGEM;
  protected readonly statusOpcoes = STATUS_CHAMADO;
  protected readonly prioridades = PRIORIDADES_CHAMADO;
  protected readonly semPrioridade = SEM_PRIORIDADE;
  protected readonly linhasEsqueleto = Array.from({ length: 8 }, (_, i) => i);

  protected readonly fila = signal<PaginaFila | null>(null);
  protected readonly carregando = signal(true);
  protected readonly erroCarregamento = signal<string | null>(null);

  /** Texto digitado; dispara busca parcial por código com debounce, Enter ou ao limpar. */
  protected readonly busca = signal('');
  protected readonly codigoBuscado = signal('');

  constructor() {
    // Busca global do cabeçalho: /chamados?busca=LUM-2026-000127 (ou parcial: 000127)
    this.route.queryParamMap?.pipe(takeUntilDestroyed()).subscribe((params) => {
      const termo = params.get('busca');
      if (!this.iniciado) {
        this.ultimoQueryBusca = termo;
        if (termo !== null) {
          this.busca.set(termo);
          this.codigoBuscado.set(termo.trim());
          this.pagina.set(1);
        }
        return;
      }
      if (termo === this.ultimoQueryBusca) return;
      this.ultimoQueryBusca = termo;
      this.busca.set(termo ?? '');
      this.codigoBuscado.set((termo ?? '').trim());
      this.pagina.set(1);
      this.carregar();
    });

    this.buscaDigitada$
      .pipe(debounceTime(350), distinctUntilChanged(), takeUntilDestroyed())
      .subscribe((termo) => {
        if (termo === this.codigoBuscado()) return;
        this.executarBusca(termo);
      });
  }


  protected readonly filtroUnidade = signal('');
  protected readonly filtroStatus = signal<StatusChamado | ''>('');
  protected readonly filtroPrioridade = signal<FiltroPrioridade>('');
  protected readonly filtroCanal = signal<CanalOrigem | ''>('');
  protected readonly somenteMeus = signal(false);
  protected readonly somenteSemResponsavel = signal(false);
  protected readonly ordenacaoAtualizado = signal<OrdenacaoFila | null>(null);
  /** Página exibida, começando em 1 (a API começa em 0). */
  protected readonly pagina = signal(1);

  /** Todas as unidades, inclusive inativas, para filtrar também chamados antigos. */
  protected readonly unidadesOpcoes = signal<{ valor: string; rotulo: string }[]>([]);

  protected readonly prioridadesOpcoes = computed(() => [
    ...this.prioridades,
    { valor: this.semPrioridade, rotulo: 'Sem prioridade' },
  ]);

  protected readonly itensPagina = computed(() => this.fila()?.itens ?? []);

  protected readonly totalEstourados = computed<number>(() => {
    this.slaService.agora();
    const itens = this.itensPagina();
    return itens.filter((ch) => this.obterSla(ch).situacao === 'ESTOURADO').length;
  });

  /** Cartões do topo: contagem do servidor com os filtros atuais, menos o de status. */
  protected readonly indicadores = computed<Indicador[]>(() => {
    const fila = this.fila();
    const totais = fila?.totais_por_status;
    const contar = (...status: StatusChamado[]) =>
      status.reduce((soma, s) => soma + (totais?.[s] ?? 0), 0);
    return [
      { id: 'abertos', rotulo: 'Abertos', corPonto: 'bg-[#ff6a3d]', valor: contar('ABERTO', 'REABERTO') },
      { id: 'triagem', rotulo: 'Em triagem', corPonto: 'bg-[#14b8a6]', valor: contar('EM_TRIAGEM') },
      { id: 'atendimento', rotulo: 'Em atendimento', corPonto: 'bg-[#0ea5e9]', valor: contar('EM_ATENDIMENTO') },
      { id: 'aguardando', rotulo: 'Aguardando', corPonto: 'bg-[#f0a202]', valor: contar('AGUARDANDO') },
      {
        id: 'estourados',
        rotulo: 'Estourados',
        corPonto: 'bg-[#dc2626]',
        valor: fila?.total_estourados ?? null,
        dica: 'Só são considerados estourados chamados ativos em andamento com SLA ultrapassado — chamados cancelados, encerrados (resolvidos, fechados ou mesclados) e pausados aguardando solicitante não entram nesta contagem.',
      },
    ];
  });

  protected readonly totalPaginas = computed(() => Math.max(1, this.fila()?.total_paginas ?? 1));

  protected readonly paginaAtual = computed(() => Math.min(this.pagina(), this.totalPaginas()));

  /** Botões de página ao redor da atual, para não listar dezenas de páginas. */
  protected readonly paginas = computed(() => {
    const total = this.totalPaginas();
    const inicio = Math.max(
      1,
      Math.min(this.paginaAtual() - Math.floor(PAGINAS_VISIVEIS / 2), total - PAGINAS_VISIVEIS + 1),
    );
    const fim = Math.min(total, inicio + PAGINAS_VISIVEIS - 1);
    return Array.from({ length: fim - inicio + 1 }, (_, i) => inicio + i);
  });

  protected readonly faixaExibida = computed(() => {
    const fila = this.fila();
    const total = fila?.total_itens ?? 0;
    if (!fila || total === 0) return { inicio: 0, fim: 0, total };
    const inicio = fila.pagina * fila.tamanho + 1;
    return { inicio, fim: inicio + fila.itens.length - 1, total };
  });

  /** Algum chamado da página traz SLA (só no modo simulado, por enquanto). */
  protected readonly temSla = computed(() => this.itensPagina().some((c) => !!c.sla));

  protected readonly temFiltroAtivo = computed(
    () =>
      !!this.codigoBuscado() ||
      (!this.unidadeFixaGestor() && !!this.filtroUnidade()) ||
      !!this.filtroStatus() ||
      !!this.filtroPrioridade() ||
      !!this.filtroCanal() ||
      this.somenteMeus() ||
      this.somenteSemResponsavel() ||
      !!this.ordenacaoAtualizado(),
  );

  ngOnInit(): void {
    this.iniciado = true;
    const fixa = this.unidadeFixaGestor();
    if (fixa) {
      this.filtroUnidade.set(fixa.id);
    }
    this.carregarUnidades();
    this.carregar();
  }

  protected carregar(): void {
    this.requisicao?.unsubscribe();
    this.carregando.set(true);
    this.erroCarregamento.set(null);
    this.requisicao = this.chamadoService
      .listar(this.filtrosAtuais(), this.pagina() - 1, TAMANHO_PAGINA_FILA)
      .pipe(finalize(() => this.carregando.set(false)))
      .subscribe({
        next: (fila) => this.fila.set(fila),
        error: (erro) => this.erroCarregamento.set(extrairMensagensErro(erro)[0]),
      });
  }

  protected atualizarFiltro<T>(alvo: { set(valor: T): void }, valor: T): void {
    alvo.set(valor);
    this.pagina.set(1);
    this.carregar();
  }

  /** "Meus" e "sem responsável" se excluem: juntos, o resultado seria sempre vazio. */
  protected alternarMeus(marcado: boolean): void {
    this.somenteMeus.set(marcado);
    if (marcado) this.somenteSemResponsavel.set(false);
    this.pagina.set(1);
    this.carregar();
  }

  protected alternarSemResponsavel(marcado: boolean): void {
    this.somenteSemResponsavel.set(marcado);
    if (marcado) this.somenteMeus.set(false);
    this.pagina.set(1);
    this.carregar();
  }

  protected digitarBusca(texto: string): void {
    this.busca.set(texto);
    const normalizado = texto.trim();
    if (!normalizado) {
      this.buscaDigitada$.next('');
      if (this.codigoBuscado() || this.ultimoQueryBusca !== null) {
        this.executarBusca('');
      }
      return;
    }
    this.buscaDigitada$.next(normalizado);
  }

  protected aplicarBusca(): void {
    const termo = this.busca().trim();
    this.buscaDigitada$.next(termo);
    this.executarBusca(termo);
  }

  private executarBusca(termo: string): void {
    this.codigoBuscado.set(termo);
    this.pagina.set(1);
    this.sincronizarQueryBusca(termo || null);
    this.carregar();
  }

  private sincronizarQueryBusca(busca: string | null): void {
    if (this.ultimoQueryBusca === busca) return;
    if (!busca && this.ultimoQueryBusca === null) return;
    this.ultimoQueryBusca = busca;
    if (this.router.url.startsWith('/chamados')) {
      void this.router
        .navigate(['/chamados'], {
          queryParams: { busca },
          queryParamsHandling: 'merge',
          replaceUrl: true,
        })
        .catch(() => false);
    }
  }

  /** Alterna a ordenação da coluna Atualizado em 3 cliques: padrão -> maior p/ menor -> menor p/ maior -> padrão. */
  protected alternarOrdenacaoAtualizado(): void {
    const atual = this.ordenacaoAtualizado();
    const proximo: OrdenacaoFila | null =
      atual === null ? 'ATUALIZADO_DESC' : atual === 'ATUALIZADO_DESC' ? 'ATUALIZADO_ASC' : null;
    this.ordenacaoAtualizado.set(proximo);
    this.pagina.set(1);
    this.carregar();
  }

  protected limparFiltros(): void {
    this.busca.set('');
    this.buscaDigitada$.next('');
    this.codigoBuscado.set('');
    this.sincronizarQueryBusca(null);
    this.filtroUnidade.set(this.unidadeFixaGestor()?.id ?? '');
    this.filtroStatus.set('');
    this.filtroPrioridade.set('');
    this.filtroCanal.set('');
    this.somenteMeus.set(false);
    this.somenteSemResponsavel.set(false);
    this.ordenacaoAtualizado.set(null);
    this.pagina.set(1);
    this.carregar();
  }

  protected irParaPagina(pagina: number): void {
    const destino = Math.min(Math.max(1, pagina), this.totalPaginas());
    if (destino === this.paginaAtual()) return;
    this.pagina.set(destino);
    this.carregar();
  }

  private filtrosAtuais(): FiltrosFila {
    const prioridade = this.filtroPrioridade();
    return {
      status: this.filtroStatus() ? [this.filtroStatus() as StatusChamado] : undefined,
      unidade_id: this.filtroUnidade() || undefined,
      prioridade: prioridade && prioridade !== SEM_PRIORIDADE ? prioridade : undefined,
      sem_prioridade: prioridade === SEM_PRIORIDADE,
      canal_origem: this.filtroCanal() || undefined,
      meus: this.somenteMeus(),
      sem_responsavel: this.somenteSemResponsavel(),
      codigo: this.codigoBuscado() || undefined,
      ordenacao: this.ordenacaoAtualizado() ?? undefined,
    };
  }

  private carregarUnidades(): void {
    if (this.ehGestorUnidade() && this.unidadesGestor().length > 0) {
      this.unidadesOpcoes.set(
        [...this.unidadesGestor()]
          .sort((a, b) => a.nome.localeCompare(b.nome, 'pt-BR'))
          .map((u) => ({ valor: u.id, rotulo: u.nome })),
      );
      return;
    }
    this.unidadeService.listar().subscribe({
      next: (unidades) =>
        this.unidadesOpcoes.set(
          [...unidades]
            .sort((a, b) => a.nome.localeCompare(b.nome, 'pt-BR'))
            .map((u) => ({ valor: u.id, rotulo: u.nome })),
        ),
      error: () => this.unidadesOpcoes.set([]),
    });
  }

  protected valorInput(evento: Event): string {
    return (evento.target as HTMLInputElement | HTMLSelectElement).value;
  }

  protected marcado(evento: Event): boolean {
    return (evento.target as HTMLInputElement).checked;
  }

  protected obterPrioridade(chamado: ChamadoResumo): PrioridadeChamado | null {
    return chamado.prioridade ?? chamado.prioridade_final ?? chamado.prioridade_sugerida ?? null;
  }

  protected obterSla(chamado: ChamadoResumo): SlaChamado {
    if (chamado.sla) return chamado.sla;
    return this.slaService.calcularSla({
      aberto_em: chamado.aberto_em,
      status: chamado.status,
      prioridade: this.obterPrioridade(chamado),
      motivo_espera: chamado.motivo_espera,
      resolvido_em: chamado.resolvido_em,
      atualizado_em: chamado.atualizado_em,
    });
  }

  protected rotuloStatus(status: StatusChamado): string {
    return STATUS_CHAMADO.find((s) => s.valor === status)?.rotulo ?? status;
  }

  protected rotuloPrioridade(prioridade: PrioridadeChamado): string {
    return PRIORIDADES_CHAMADO.find((p) => p.valor === prioridade)?.rotulo ?? prioridade;
  }

  protected rotuloCanal(canal: CanalOrigem): string {
    if (canal === 'PORTAL') return 'Portal Web';
    return CANAIS_ORIGEM.find((c) => c.valor === canal)?.rotulo ?? canal;
  }

  protected estiloStatus(status: StatusChamado): string {
    return ESTILO_STATUS[status];
  }

  protected estiloPrioridade(prioridade: PrioridadeChamado): string {
    return ESTILO_PRIORIDADE[prioridade];
  }

  protected estiloSla(situacao: SituacaoSla): { texto: string; barra: string } {
    return ESTILO_SLA[situacao];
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

  protected tempoRelativo(iso: string): string {
    const minutos = Math.max(0, Math.round((Date.now() - new Date(iso).getTime()) / 60_000));
    if (minutos < 1) return 'agora';
    if (minutos < 60) return `há ${minutos} min`;
    const horas = Math.floor(minutos / 60);
    if (horas < 24) return `há ${horas} h`;
    const dias = Math.floor(horas / 24);
    return dias === 1 ? 'ontem' : `há ${dias} dias`;
  }

}
