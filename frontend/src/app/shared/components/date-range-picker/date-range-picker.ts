import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  HostListener,
  computed,
  inject,
  model,
  output,
  signal,
} from '@angular/core';

interface DiaCalendario {
  iso: string;
  numero: number;
  mesAtual: boolean;
}

const NOMES_MESES = [
  'Janeiro',
  'Fevereiro',
  'Março',
  'Abril',
  'Maio',
  'Junho',
  'Julho',
  'Agosto',
  'Setembro',
  'Outubro',
  'Novembro',
  'Dezembro',
];

const DIAS_SEMANA = ['D', 'S', 'T', 'Q', 'Q', 'S', 'S'];

/**
 * Seletor de intervalo de datas em um único calendário:
 * 1º clique define a data inicial, 2º clique define a data final e emite a seleção.
 */
@Component({
  selector: 'app-date-range-picker',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="relative inline-block">
      <button
        type="button"
        id="btn-calendario-intervalo"
        [attr.aria-expanded]="aberto()"
        aria-haspopup="dialog"
        (click)="alternar($event)"
        class="inline-flex h-9 items-center gap-2 rounded-md border border-[#e2e5ec] bg-white px-3 text-xs font-medium text-[#14161b] shadow-2xs transition hover:border-[#b0b8c6] hover:bg-[#f8f9fc] focus:border-[#2d5bff] focus:outline-none focus:ring-2 focus:ring-[#2d5bff]/20 cursor-pointer"
        [class.border-[#2d5bff]]="aberto()"
      >
        <svg class="h-3.5 w-3.5 text-[#6b7280]" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
          <rect width="18" height="18" x="3" y="4" rx="2" ry="2" />
          <line x1="16" x2="16" y1="2" y2="6" />
          <line x1="8" x2="8" y1="2" y2="6" />
          <line x1="3" x2="21" y1="10" y2="10" />
        </svg>
        <span class="tabular-nums">{{ rotuloIntervalo() }}</span>
      </button>

      @if (aberto()) {
        <div
          role="dialog"
          aria-label="Selecionar intervalo de datas"
          class="absolute right-0 z-40 mt-1.5 w-72 rounded-xl border border-[#e2e5ec] bg-white p-3.5 shadow-lg"
          (click)="$event.stopPropagation()"
        >
          <!-- Cabeçalho Mês/Ano -->
          <div class="mb-3 flex items-center justify-between">
            <button
              type="button"
              id="btn-mes-anterior"
              aria-label="Mês anterior"
              (click)="mudarMes(-1)"
              class="flex h-7 w-7 items-center justify-center rounded-md text-[#4b5563] transition hover:bg-[#f8f9fc] cursor-pointer"
            >
              <svg class="h-4 w-4" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                <path d="m15 18-6-6 6-6" />
              </svg>
            </button>
            <span class="text-xs font-bold text-[#14161b]">
              {{ nomeMesAtual() }} {{ anoVisivel() }}
            </span>
            <button
              type="button"
              id="btn-mes-proximo"
              aria-label="Próximo mês"
              (click)="mudarMes(1)"
              class="flex h-7 w-7 items-center justify-center rounded-md text-[#4b5563] transition hover:bg-[#f8f9fc] cursor-pointer"
            >
              <svg class="h-4 w-4" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                <path d="m9 18 6-6-6-6" />
              </svg>
            </button>
          </div>

          <!-- Dias da semana -->
          <div class="mb-1 grid grid-cols-7 text-center text-[10px] font-semibold text-[#9aa2b1]">
            @for (dia of diasSemana; track $index) {
              <span class="py-1">{{ dia }}</span>
            }
          </div>

          <!-- Grade de dias -->
          <div class="grid grid-cols-7 gap-y-0.5 text-center">
            @for (dia of diasDoMes(); track dia.iso) {
              <button
                type="button"
                [attr.data-iso]="dia.iso"
                [disabled]="!dia.mesAtual"
                (click)="clicarDia(dia)"
                (mouseenter)="diaHover.set(dia.iso)"
                (mouseleave)="diaHover.set(null)"
                class="flex h-8 w-full items-center justify-center text-xs tabular-nums transition"
                [class]="classeDia(dia)"
              >
                {{ dia.numero }}
              </button>
            }
          </div>

          <!-- Dica de interação -->
          <p class="mt-3 border-t border-[#e2e5ec] pt-2 text-center text-[11px] text-[#6b7280]">
            @if (aguardandoSegundoClique()) {
              Clique na data final do intervalo
            } @else {
              1º clique: início · 2º clique: fim
            }
          </p>
        </div>
      }
    </div>
  `,
})
export class DateRangePicker {
  private readonly elementRef = inject(ElementRef);

  readonly inicio = model<string>('');
  readonly fim = model<string>('');
  readonly intervaloSelecionado = output<{ inicio: string; fim: string }>();

  protected readonly diasSemana = DIAS_SEMANA;
  protected readonly aberto = signal(false);
  protected readonly mesVisivel = signal(new Date().getMonth());
  protected readonly anoVisivel = signal(new Date().getFullYear());

  protected readonly inicioRascunho = signal<string | null>(null);
  protected readonly fimRascunho = signal<string | null>(null);
  protected readonly diaHover = signal<string | null>(null);

  protected readonly aguardandoSegundoClique = computed(
    () => this.inicioRascunho() !== null && this.fimRascunho() === null,
  );

  protected readonly nomeMesAtual = computed(() => NOMES_MESES[this.mesVisivel()]);

  protected readonly rotuloIntervalo = computed(() => {
    const ini = this.inicio();
    const end = this.fim();
    if (!ini || !end) return 'Selecionar intervalo';
    return `${formatarDataBr(ini)} – ${formatarDataBr(end)}`;
  });

  protected readonly diasDoMes = computed<DiaCalendario[]>(() => {
    const ano = this.anoVisivel();
    const mes = this.mesVisivel();
    const primeiroDiaSemana = new Date(ano, mes, 1).getDay();
    const totalDiasMes = new Date(ano, mes + 1, 0).getDate();
    const totalDiasMesAnterior = new Date(ano, mes, 0).getDate();

    const lista: DiaCalendario[] = [];

    for (let i = primeiroDiaSemana - 1; i >= 0; i--) {
      const d = totalDiasMesAnterior - i;
      const data = new Date(ano, mes - 1, d);
      lista.push({ iso: formatarIsoLocal(data), numero: d, mesAtual: false });
    }

    for (let d = 1; d <= totalDiasMes; d++) {
      const data = new Date(ano, mes, d);
      lista.push({ iso: formatarIsoLocal(data), numero: d, mesAtual: true });
    }

    const restante = 42 - lista.length;
    for (let d = 1; d <= restante; d++) {
      const data = new Date(ano, mes + 1, d);
      lista.push({ iso: formatarIsoLocal(data), numero: d, mesAtual: false });
    }

    return lista;
  });

  @HostListener('document:click', ['$event'])
  protected fecharAoClicarFora(evento: MouseEvent): void {
    if (!this.elementRef.nativeElement.contains(evento.target)) {
      this.aberto.set(false);
    }
  }

  @HostListener('document:keydown.escape')
  protected fecharComEsc(): void {
    this.aberto.set(false);
  }

  protected alternar(evento: MouseEvent): void {
    evento.stopPropagation();
    const vaiAbrir = !this.aberto();
    this.aberto.set(vaiAbrir);
    if (vaiAbrir) {
      this.inicioRascunho.set(this.inicio() || null);
      this.fimRascunho.set(this.fim() || null);
      const referencia = this.inicio() ? new Date(`${this.inicio()}T12:00:00`) : new Date();
      this.mesVisivel.set(referencia.getMonth());
      this.anoVisivel.set(referencia.getFullYear());
    }
  }

  protected mudarMes(delta: number): void {
    const novaData = new Date(this.anoVisivel(), this.mesVisivel() + delta, 1);
    this.mesVisivel.set(novaData.getMonth());
    this.anoVisivel.set(novaData.getFullYear());
  }

  protected clicarDia(dia: DiaCalendario): void {
    if (!dia.mesAtual) return;

    const ini = this.inicioRascunho();
    const end = this.fimRascunho();

    // 1º clique (ou reiniciando uma seleção já concluída)
    if (ini === null || end !== null) {
      this.inicioRascunho.set(dia.iso);
      this.fimRascunho.set(null);
      return;
    }

    // 2º clique: ordena caso o usuário clique primeiro no fim e depois no início
    const [dataInicial, dataFinal] = dia.iso < ini ? [dia.iso, ini] : [ini, dia.iso];
    this.inicioRascunho.set(dataInicial);
    this.fimRascunho.set(dataFinal);
    this.inicio.set(dataInicial);
    this.fim.set(dataFinal);
    this.aberto.set(false);
    this.intervaloSelecionado.emit({ inicio: dataInicial, fim: dataFinal });
  }

  protected classeDia(dia: DiaCalendario): string {
    if (!dia.mesAtual) {
      return 'text-[#cbd5e1] cursor-default';
    }

    const ini = this.inicioRascunho();
    const fimEfetivo = this.fimRascunho() ?? this.diaHover();

    if (ini && fimEfetivo) {
      const [menor, maior] = fimEfetivo < ini ? [fimEfetivo, ini] : [ini, fimEfetivo];
      if (dia.iso === menor && dia.iso === maior) {
        return 'rounded-md bg-[#2d5bff] font-bold text-white cursor-pointer';
      }
      if (dia.iso === menor) {
        return 'rounded-l-md bg-[#2d5bff] font-bold text-white cursor-pointer';
      }
      if (dia.iso === maior) {
        return 'rounded-r-md bg-[#2d5bff] font-bold text-white cursor-pointer';
      }
      if (dia.iso > menor && dia.iso < maior) {
        return 'bg-[#e8edff] font-medium text-[#1e3fcc] cursor-pointer';
      }
    } else if (ini && dia.iso === ini) {
      return 'rounded-md bg-[#2d5bff] font-bold text-white cursor-pointer';
    }

    return 'rounded-md text-[#363b47] hover:bg-[#f1f5f9] cursor-pointer';
  }
}

function formatarIsoLocal(data: Date): string {
  const ano = data.getFullYear();
  const mes = String(data.getMonth() + 1).padStart(2, '0');
  const dia = String(data.getDate()).padStart(2, '0');
  return `${ano}-${mes}-${dia}`;
}

function formatarDataBr(iso: string): string {
  const [ano, mes, dia] = iso.split('-');
  if (!ano || !mes || !dia) return iso;
  return `${dia}/${mes}/${ano}`;
}
