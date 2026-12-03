import { DOCUMENT } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  OnDestroy,
  OnInit,
  effect,
  inject,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { CanalOrigem, MensagemChatItem } from '../../models/chamado.model';

const INTERVALO_POLLING_PADRAO_MS = 15_000;
const LIMITE_CARACTERES_MENSAGEM = 2000;

@Component({
  selector: 'app-chat-thread',
  template: `
    <div class="flex flex-col rounded-xl border border-[#e2e5ec] bg-white shadow-xs">
      <!-- Cabeçalho do Chat -->
      <div class="flex flex-wrap items-center justify-between gap-2 border-b border-[#e2e5ec] px-5 py-3.5">
        <div class="flex items-center gap-2.5">
          <div class="flex h-8 w-8 items-center justify-center rounded-lg bg-[#2d5bff]/10 text-[#2d5bff]">
            <svg class="h-4 w-4" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <path d="M21 11.5a8.38 8.38 0 0 1-.9 3.8 8.5 8.5 0 0 1-7.6 4.7 8.38 8.38 0 0 1-3.8-.9L3 21l1.9-5.7a8.38 8.38 0 0 1-.9-3.8 8.5 8.5 0 0 1 4.7-7.6 8.38 8.38 0 0 1 3.8-.9h.5a8.48 8.48 0 0 1 8 8v.5z" />
            </svg>
          </div>
          <div>
            <h3 class="text-sm font-bold text-[#14161b]">{{ titulo() }}</h3>
            <p class="text-[11px] text-[#6b7280]">{{ subtitulo() }}</p>
          </div>
        </div>

        <button
          type="button"
          id="btn-atualizar-chat"
          (click)="atualizarThread.emit()"
          class="inline-flex items-center gap-1.5 rounded-lg border border-[#e2e5ec] bg-[#f8f9fc] px-2.5 py-1 text-[11px] font-semibold text-[#363b47] transition hover:border-[#2d5bff] hover:text-[#2d5bff]"
          title="Sincronizar mensagens agora"
        >
          <svg class="h-3.5 w-3.5" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
            <path d="M21 12a9 9 0 1 1-9-9c2.52 0 4.93 1 6.74 2.74L21 8" />
            <path d="M21 3v5h-5" />
          </svg>
          Atualizar
        </button>
      </div>

      <!-- Área de Bolhas -->
      <div
        #containerMensagens
        class="max-h-[420px] min-h-[200px] space-y-3 overflow-y-auto bg-[#f8f9fc] p-4"
        aria-live="polite"
      >
        @if (!mensagens().length) {
          <div class="flex flex-col items-center justify-center py-10 text-center">
            <p class="text-xs font-medium text-[#6b7280]">Nenhuma mensagem registrada nesta conversa ainda.</p>
            <p class="mt-1 text-[11px] text-[#9aa2b1]">Envie uma mensagem de texto abaixo para iniciar o diálogo.</p>
          </div>
        } @else {
          @for (msg of mensagens(); track msg.id) {
            <div class="flex flex-col" [class]="ehMinhaMensagem(msg) ? 'items-end' : 'items-start'">
              <div
                class="max-w-[85%] rounded-2xl px-3.5 py-2.5 text-xs shadow-xs sm:max-w-[75%]"
                [class]="estiloBolha(msg)"
              >
                <div class="mb-1 flex flex-wrap items-center gap-1.5 text-[10px]">
                  <span class="font-bold">{{ msg.autorNome }}</span>
                  <span [class]="ehMinhaMensagem(msg) && !msg.interna ? 'text-white/75' : 'text-[#6b7280]'">
                    · {{ rotuloCanal(msg.canal) }}
                  </span>
                  @if (msg.interna) {
                    <span class="rounded bg-[#f59e0b]/25 px-1.5 py-0.5 font-bold text-[#92400e]">
                      Nota interna (só TI)
                    </span>
                  }
                </div>
                <p class="whitespace-pre-line leading-relaxed break-words">{{ msg.conteudo }}</p>
              </div>
              <time class="mt-1 px-1 text-[10px] text-[#9aa2b1] tabular-nums">
                {{ msg.dataHoraLocal }}
              </time>
            </div>
          }
        }
      </div>

      <!-- Compositor (somente texto) -->
      @if (bloqueado()) {
        <div class="border-t border-[#e2e5ec] bg-[#f8f9fc] px-5 py-3.5 text-xs text-[#64748b]">
          {{ mensagemBloqueio() }}
        </div>
      } @else {
        <div class="border-t border-[#e2e5ec] bg-white p-4">
          @if (permitirNotaInterna()) {
            <label class="mb-2.5 inline-flex cursor-pointer items-center gap-2 rounded-lg border px-2.5 py-1.5 text-[11px] font-medium transition"
              [class]="enviarComoInterna()
                ? 'border-[#f59e0b] bg-[#fffbeb] text-[#92400e]'
                : 'border-[#e2e5ec] bg-[#f8f9fc] text-[#4b5563]'"
            >
              <input
                id="chk-chat-nota-interna"
                type="checkbox"
                [checked]="enviarComoInterna()"
                (change)="alternarNotaInterna($any($event.target).checked)"
                class="h-3.5 w-3.5 rounded border-[#cbd5e1] accent-[#d97706]"
              />
              <span>
                Enviar como <strong>nota interna</strong> (oculta do solicitante · não envia e-mail)
              </span>
            </label>
          }

          <div class="flex flex-col gap-2">
            <textarea
              id="chat-thread-input"
              rows="3"
              [value]="rascunho()"
              (input)="rascunho.set($any($event.target).value)"
              (keydown)="aoPressionarTecla($event)"
              [placeholder]="placeholder()"
              [attr.maxlength]="limiteCaracteres"
              [disabled]="enviando()"
              class="w-full resize-y rounded-lg border border-[#e2e5ec] bg-white p-3 text-xs text-[#14161b] placeholder:text-[#9aa2b1] focus:border-[#2d5bff] focus:outline-none focus:ring-1 focus:ring-[#2d5bff] disabled:bg-[#f8f9fc]"
            ></textarea>

            <div class="flex flex-wrap items-center justify-between gap-2">
              <span class="text-[11px] text-[#6b7280] tabular-nums">
                Apenas texto · {{ rascunho().length }}/{{ limiteCaracteres }}
                <span class="hidden sm:inline text-[#9aa2b1]">· Enter envia, Shift+Enter quebra linha</span>
              </span>
              <button
                type="button"
                id="btn-enviar-mensagem-chat"
                (click)="submeter()"
                [disabled]="enviando() || !rascunho().trim()"
                class="inline-flex items-center gap-1.5 rounded-lg px-4 py-2 text-xs font-semibold text-white shadow-xs transition disabled:cursor-not-allowed disabled:opacity-50"
                [class]="enviarComoInterna()
                  ? 'bg-[#d97706] hover:bg-[#b45309]'
                  : 'bg-[#2d5bff] hover:bg-[#1e3fcc]'"
              >
                @if (enviando()) {
                  <span>Enviando...</span>
                } @else if (enviarComoInterna()) {
                  <span>Salvar nota interna</span>
                } @else {
                  <span>Enviar mensagem</span>
                }
              </button>
            </div>
          </div>
        </div>
      }
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ChatThreadComponent implements OnInit, OnDestroy {
  private readonly doc = inject(DOCUMENT);
  private readonly containerRef = viewChild<ElementRef<HTMLElement>>('containerMensagens');

  readonly mensagens = input.required<MensagemChatItem[]>();
  readonly perfil = input.required<'SOLICITANTE' | 'ANALISTA'>();
  readonly titulo = input<string>('Conversa do Chamado');
  readonly subtitulo = input<string>('Mensagens de texto sincronizadas automaticamente (a cada 15s)');
  readonly bloqueado = input<boolean>(false);
  readonly mensagemBloqueio = input<string>('Este chamado está encerrado e não aceita novas mensagens.');
  readonly enviando = input<boolean>(false);
  readonly placeholder = input<string>('Escreva sua mensagem de texto aqui...');
  readonly permitirNotaInterna = input<boolean>(false);
  readonly pollingAtivo = input<boolean>(true);
  readonly intervaloPollingMs = input<number>(INTERVALO_POLLING_PADRAO_MS);

  readonly enviarMensagem = output<{ conteudo: string; interna: boolean }>();
  readonly atualizarThread = output<void>();

  protected readonly limiteCaracteres = LIMITE_CARACTERES_MENSAGEM;
  protected readonly rascunho = signal('');
  protected readonly enviarComoInterna = signal(false);

  private timerPolling: ReturnType<typeof setInterval> | null = null;
  private ultimaQuantidade = 0;

  private readonly aoMudarVisibilidade = (): void => {
    if (this.pollingAtivo() && this.doc.visibilityState === 'visible') {
      this.atualizarThread.emit();
    }
  };

  constructor() {
    effect(() => {
      const lista = this.mensagens();
      if (lista.length > this.ultimaQuantidade) {
        this.ultimaQuantidade = lista.length;
        queueMicrotask(() => {
          const el = this.containerRef()?.nativeElement;
          if (el) {
            el.scrollTop = el.scrollHeight;
          }
        });
      } else {
        this.ultimaQuantidade = lista.length;
      }
    });
  }

  ngOnInit(): void {
    this.doc.addEventListener('visibilitychange', this.aoMudarVisibilidade);
    this.timerPolling = setInterval(() => {
      if (this.pollingAtivo() && this.doc.visibilityState === 'visible') {
        this.atualizarThread.emit();
      }
    }, this.intervaloPollingMs());
  }

  ngOnDestroy(): void {
    this.doc.removeEventListener('visibilitychange', this.aoMudarVisibilidade);
    if (this.timerPolling) {
      clearInterval(this.timerPolling);
      this.timerPolling = null;
    }
  }

  protected ehMinhaMensagem(msg: MensagemChatItem): boolean {
    if (this.perfil() === 'SOLICITANTE') {
      return msg.direcao === 'RECEBIDO';
    }
    return msg.direcao === 'ENVIADO';
  }

  protected estiloBolha(msg: MensagemChatItem): string {
    if (msg.interna) {
      return 'border border-[#f59e0b]/40 bg-[#fffbeb] text-[#78350f] rounded-br-sm';
    }
    if (this.ehMinhaMensagem(msg)) {
      return 'bg-[#2d5bff] text-white rounded-br-sm';
    }
    return 'border border-[#e2e5ec] bg-white text-[#14161b] rounded-bl-sm';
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

  protected alternarNotaInterna(valor: boolean): void {
    this.enviarComoInterna.set(valor);
  }

  protected aoPressionarTecla(evento: KeyboardEvent): void {
    if (evento.key === 'Enter' && !evento.shiftKey) {
      evento.preventDefault();
      this.submeter();
    }
  }

  protected submeter(): void {
    const conteudo = this.rascunho().trim();
    if (!conteudo || this.enviando() || this.bloqueado()) return;
    this.enviarMensagem.emit({
      conteudo,
      interna: this.permitirNotaInterna() && this.enviarComoInterna(),
    });
    this.rascunho.set('');
  }
}
