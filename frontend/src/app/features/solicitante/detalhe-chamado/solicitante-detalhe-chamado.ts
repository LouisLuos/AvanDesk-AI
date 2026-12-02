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
import { ChamadoService } from '../../../core/services/chamado.service';
import { SolicitanteChamadoService } from '../../../core/services/solicitante-chamado.service';
import { ToastService } from '../../../core/services/toast.service';
import { ChatThreadComponent } from '../../../shared/components/chat-thread/chat-thread';
import {
  AnexoApiResponse,
  MensagemChatItem,
  StatusChamado,
} from '../../../shared/models/chamado.model';
import { SolicitanteChamadoDetalhe } from '../../../shared/models/solicitante-chamado.model';
import { extrairMensagensErro } from '../../../shared/utils/api-error';
import { formatarDataHoraLocal } from '../../../shared/utils/chamado-detalhe.mapper';

@Component({
  selector: 'app-solicitante-detalhe-chamado',
  imports: [RouterLink, ChatThreadComponent],
  templateUrl: './solicitante-detalhe-chamado.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SolicitanteDetalheChamado implements OnInit, OnDestroy {
  private readonly route = inject(ActivatedRoute);
  private readonly solicitanteService = inject(SolicitanteChamadoService);
  private readonly chamadoService = inject(ChamadoService);
  private readonly toast = inject(ToastService);

  private readonly idChamado = signal<string | null>(this.route.snapshot.paramMap.get('id'));

  protected readonly carregando = signal(true);
  protected readonly erro = signal<string | null>(null);
  protected readonly chamado = signal<SolicitanteChamadoDetalhe | null>(null);
  protected readonly enviandoMensagem = signal(false);
  protected readonly confirmandoResolucao = signal(false);

  protected readonly anexos = signal<AnexoApiResponse[]>([]);
  protected readonly anexoParaConfirmar = signal<AnexoApiResponse | null>(null);
  protected readonly carregandoAnexoId = signal<string | null>(null);
  protected readonly anexosRevelados = signal<Record<string, { url: string; mimeType: string; nome: string }>>({});

  protected readonly chamadoEncerrado = computed(() => {
    const status = this.chamado()?.status;
    return status === 'FECHADO' || status === 'CANCELADO' || status === 'MESCLADO';
  });

  protected readonly mensagensChat = computed<MensagemChatItem[]>(() => {
    const item = this.chamado();
    if (!item?.mensagens?.length) return [];
    return item.mensagens.map((m) => ({
      id: m.id,
      canal: m.canal,
      direcao: m.direcao,
      conteudo: m.conteudo,
      dataHoraLocal: formatarDataHoraLocal(m.ocorrido_em),
      autorNome: m.direcao === 'RECEBIDO' ? 'Você' : m.autor_nome || 'Equipe de Suporte',
      interna: false,
    }));
  });

  constructor() {
    this.route.paramMap.pipe(takeUntilDestroyed()).subscribe((params) => {
      const novoId = params.get('id');
      if (novoId && novoId !== this.idChamado()) {
        this.idChamado.set(novoId);
        this.carregar();
      }
    });
  }

  ngOnInit(): void {
    this.carregar();
  }

  ngOnDestroy(): void {
    Object.values(this.anexosRevelados()).forEach((item) => URL.revokeObjectURL(item.url));
  }

  protected carregar(): void {
    const id = this.idChamado();
    if (!id) {
      this.erro.set('Identificador do chamado não informado.');
      this.carregando.set(false);
      return;
    }

    this.carregando.set(true);
    this.erro.set(null);

    this.solicitanteService
      .detalharMeuChamado(id)
      .pipe(finalize(() => this.carregando.set(false)))
      .subscribe({
        next: (dados) => {
          this.chamado.set(dados);
          this.carregarAnexos(id);
        },
        error: (err) => {
          if (err?.status === 404 || err?.status === 403) {
            this.erro.set('Chamado não encontrado ou você não tem permissão para visualizá-lo.');
          } else {
            this.erro.set('Não foi possível carregar os detalhes deste chamado.');
          }
        },
      });
  }

  protected atualizarMensagensSilencioso(): void {
    const id = this.idChamado();
    if (!id) return;

    this.solicitanteService.listarMensagens(id).subscribe({
      next: (mensagens) => {
        const atual = this.chamado();
        if (!atual) return;
        if (mensagens.length !== atual.mensagens.length) {
          this.solicitanteService.detalharMeuChamado(id).subscribe({
            next: (detalhe) => this.chamado.set(detalhe),
          });
        }
      },
    });
  }

  protected enviarMensagem(evento: { conteudo: string; interna: boolean }): void {
    const id = this.idChamado();
    const antes = this.chamado()?.status;
    if (!id) return;

    this.enviandoMensagem.set(true);
    this.solicitanteService
      .enviarMensagem(id, evento.conteudo)
      .pipe(finalize(() => this.enviandoMensagem.set(false)))
      .subscribe({
        next: (atualizado) => {
          this.chamado.set(atualizado);
          if (antes === 'AGUARDANDO' && atualizado.status === 'EM_ATENDIMENTO') {
            this.toast.sucesso('Resposta enviada! O atendimento foi retomado pela equipe.');
          } else if (antes === 'RESOLVIDO' && atualizado.status === 'REABERTO') {
            this.toast.sucesso('Chamado reaberto com sua mensagem.');
          } else {
            this.toast.sucesso('Mensagem enviada.');
          }
        },
        error: (err) => {
          const msg = extrairMensagensErro(err)[0] ?? 'Não foi possível enviar a mensagem.';
          this.toast.erro(msg);
        },
      });
  }

  protected confirmarResolucao(): void {
    const id = this.idChamado();
    if (!id) return;

    this.confirmandoResolucao.set(true);
    this.solicitanteService
      .confirmarResolucao(id)
      .pipe(finalize(() => this.confirmandoResolucao.set(false)))
      .subscribe({
        next: (atualizado) => {
          this.chamado.set(atualizado);
          this.toast.sucesso('Solução confirmada! O chamado foi encerrado como Fechado.');
        },
        error: (err) => {
          const msg = extrairMensagensErro(err)[0] ?? 'Não foi possível confirmar a solução.';
          this.toast.erro(msg);
        },
      });
  }

  protected solicitarVisualizacaoAnexo(anexo: AnexoApiResponse): void {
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
          if (anexo.mime_type.startsWith('image/')) {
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
          this.toast.sucesso('Visualização registrada no histórico de auditoria.');
        },
        error: (err) => {
          const msg = extrairMensagensErro(err)[0] ?? 'Não foi possível abrir o anexo.';
          this.toast.erro(msg);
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

  protected formatarData(iso?: string | null): string {
    return iso ? formatarDataHoraLocal(iso) : '';
  }

  protected formatarTamanhoBytes(bytes: number): string {
    if (bytes < 1024 * 1024) return `${Math.max(1, Math.round(bytes / 1024))} KB`;
    return `${(bytes / (1024 * 1024)).toFixed(1).replace('.', ',')} MB`;
  }

  protected rotuloStatus(status: StatusChamado): string {
    const mapa: Record<StatusChamado, string> = {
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
    return mapa[status] ?? status;
  }

  protected estiloStatus(status: StatusChamado): string {
    const estilos: Record<StatusChamado, string> = {
      ABERTO: 'bg-[#ff6a3d]/10 text-[#ff6a3d]',
      EM_TRIAGEM: 'bg-[#14b8a6]/10 text-[#0f766e]',
      EM_ATENDIMENTO: 'bg-[#0ea5e9]/10 text-[#0369a1]',
      AGUARDANDO: 'bg-[#f59e0b]/15 text-[#b45309]',
      RESOLVIDO: 'bg-[#22c55e]/15 text-[#15803d]',
      REABERTO: 'bg-[#e5484d]/10 text-[#b91c1c]',
      FECHADO: 'bg-[#64748b]/15 text-[#475569]',
      CANCELADO: 'bg-[#94a3b8]/15 text-[#64748b]',
      MESCLADO: 'bg-[#8b5cf6]/10 text-[#6d28d9]',
    };
    return estilos[status] ?? 'bg-[#e2e5ec] text-[#363b47]';
  }

  private carregarAnexos(chamadoId: string): void {
    this.chamadoService.listarAnexos(chamadoId).subscribe({
      next: (lista) => this.anexos.set(lista),
      error: () => this.anexos.set([]),
    });
  }
}
