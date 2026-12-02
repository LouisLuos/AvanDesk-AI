import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { catchError, finalize, forkJoin, of } from 'rxjs';
import { PERFIL_GESTOR_UNIDADE } from '../../../core/config/perfis';
import { AuthService } from '../../../core/services/auth.service';
import {
  DashboardService,
  FiltrosDashboard,
} from '../../../core/services/dashboard.service';
import { ListasChamadoService } from '../../../core/services/listas-chamado.service';
import { ToastService } from '../../../core/services/toast.service';
import { UnidadeService } from '../../../core/services/unidade.service';
import {
  CustomDropdown,
  OpcaoDropdown,
} from '../../../shared/components/custom-dropdown/custom-dropdown';
import { DateRangePicker } from '../../../shared/components/date-range-picker/date-range-picker';
import { ItemLista } from '../../../shared/models/chamado.model';
import {
  AgrupamentoVolumeBarras,
  DashboardResumoHu23,
  DistribuicaoPrioridadesHu23,
  ItemDistribuicaoPrioridade,
  VolumeBarrasHu23,
} from '../../../shared/models/dashboard.model';
import { Unidade } from '../../../shared/models/unidade.model';
import { extrairMensagensErro } from '../../../shared/utils/api-error';

type PeriodoDias = '7' | '30' | '90' | 'custom';

interface SegmentoRosca {
  prioridade: ItemDistribuicaoPrioridade['prioridade'];
  codigo: string;
  rotulo: string;
  quantidade: number;
  percentual: number;
  cor: string;
  dashArray: string;
  dashOffset: number;
}

const CORES_PRIORIDADE: Record<ItemDistribuicaoPrioridade['prioridade'], string> = {
  ALTA: '#dc2626',
  MEDIA: '#f59e0b',
  BAIXA: '#64748b',
  SEM_PRIORIDADE: '#cbd5e1',
};

const RAIO_ROSCA = 54;
const CIRCUNFERENCIA_ROSCA = 2 * Math.PI * RAIO_ROSCA;

@Component({
  selector: 'app-painel-metricas',
  imports: [CustomDropdown, DateRangePicker],
  templateUrl: './painel-metricas.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PainelMetricas implements OnInit {
  private readonly dashboardService = inject(DashboardService);
  private readonly unidadeService = inject(UnidadeService);
  private readonly listasService = inject(ListasChamadoService);
  private readonly authService = inject(AuthService);
  private readonly toast = inject(ToastService);

  protected readonly raioRosca = RAIO_ROSCA;
  protected readonly circunferenciaRosca = CIRCUNFERENCIA_ROSCA;

  protected readonly opcoesPeriodo: OpcaoDropdown[] = [
    { valor: '7', rotulo: 'Últimos 7 dias' },
    { valor: '30', rotulo: 'Últimos 30 dias' },
    { valor: '90', rotulo: 'Últimos 90 dias' },
    { valor: 'custom', rotulo: 'Período personalizado' },
  ];

  protected readonly periodoSelecionado = signal<PeriodoDias>('30');
  protected readonly dataInicioCustom = signal('');
  protected readonly dataFimCustom = signal('');
  protected readonly unidadeSelecionada = signal('');
  protected readonly categoriaSelecionada = signal('');
  protected readonly agrupamentoSelecionado = signal<AgrupamentoVolumeBarras>('DIARIO');

  protected readonly unidades = signal<Unidade[]>([]);
  protected readonly categorias = signal<ItemLista[]>([]);

  protected readonly carregando = signal(true);
  protected readonly carregandoBarras = signal(false);
  protected readonly erro = signal<string | null>(null);

  protected readonly resumo = signal<DashboardResumoHu23 | null>(null);
  protected readonly volumeBarras = signal<VolumeBarrasHu23 | null>(null);
  protected readonly distribuicaoPrioridades = signal<DistribuicaoPrioridadesHu23 | null>(null);

  protected readonly ehGestorUnidade = computed(
    () => this.authService.usuario()?.perfil === PERFIL_GESTOR_UNIDADE,
  );

  protected readonly opcoesAgrupamento = computed<OpcaoDropdown[]>(() => {
    const base: OpcaoDropdown[] = [
      { valor: 'DIARIO', rotulo: 'Por dia' },
      { valor: 'SEMANAL', rotulo: 'Por semana' },
      { valor: 'MENSAL', rotulo: 'Por mês' },
      { valor: 'CATEGORIA', rotulo: 'Por categoria' },
    ];
    if (!this.ehGestorUnidade()) {
      base.splice(3, 0, { valor: 'UNIDADE', rotulo: 'Por unidade' });
    }
    return base;
  });

  protected readonly opcoesUnidade = computed<OpcaoDropdown[]>(() => [
    { valor: '', rotulo: 'Todas as unidades' },
    ...this.unidades().map((u) => ({ valor: u.id, rotulo: u.nome })),
  ]);

  protected readonly opcoesCategoria = computed<OpcaoDropdown[]>(() => [
    { valor: '', rotulo: 'Todas as categorias' },
    ...this.categorias().map((c) => ({ valor: c.id, rotulo: c.nome })),
  ]);

  protected readonly maxVolumeBarras = computed(() => {
    const itens = this.volumeBarras()?.itens ?? [];
    return itens.reduce((max, item) => Math.max(max, item.volume), 0);
  });

  protected readonly segmentosRosca = computed<SegmentoRosca[]>(() => {
    const dist = this.distribuicaoPrioridades();
    if (!dist || dist.total_geral <= 0) {
      return [];
    }

    let acumulado = 0;
    return dist.itens
      .filter((item) => item.quantidade > 0)
      .map((item) => {
        const fracao = item.quantidade / dist.total_geral;
        const comprimento = fracao * CIRCUNFERENCIA_ROSCA;
        const offset = -acumulado;
        acumulado += comprimento;
        return {
          prioridade: item.prioridade,
          codigo: item.codigo,
          rotulo: item.rotulo,
          quantidade: item.quantidade,
          percentual: item.percentual,
          cor: CORES_PRIORIDADE[item.prioridade],
          dashArray: `${comprimento} ${CIRCUNFERENCIA_ROSCA - comprimento}`,
          dashOffset: offset,
        };
      });
  });

  ngOnInit(): void {
    this.inicializarDatasCustom();
    this.carregarListasFiltro();
    this.carregarPainel();
  }

  protected selecionarPeriodo(valor: string): void {
    const periodo = (valor as PeriodoDias) || '30';
    this.periodoSelecionado.set(periodo);
    if (periodo !== 'custom') {
      this.carregarPainel();
    }
  }

  protected aplicarPeriodoPersonalizado(intervalo?: { inicio: string; fim: string }): void {
    if (intervalo) {
      this.dataInicioCustom.set(intervalo.inicio);
      this.dataFimCustom.set(intervalo.fim);
    }
    if (!this.dataInicioCustom() || !this.dataFimCustom()) {
      this.toast.erro('Informe as datas inicial e final.');
      return;
    }
    this.carregarPainel();
  }

  protected selecionarUnidade(valor: string): void {
    this.unidadeSelecionada.set(valor);
    this.carregarPainel();
  }

  protected selecionarCategoria(valor: string): void {
    this.categoriaSelecionada.set(valor);
    this.carregarPainel();
  }

  protected selecionarAgrupamento(valor: string): void {
    this.agrupamentoSelecionado.set((valor as AgrupamentoVolumeBarras) || 'DIARIO');
    this.recarregarApenasBarras();
  }

  protected carregarPainel(): void {
    const filtros = this.montarFiltros();
    if (!filtros) return;

    this.carregando.set(true);
    this.erro.set(null);

    forkJoin({
      resumo: this.dashboardService.obterResumo(filtros),
      barras: this.dashboardService.obterVolumeBarras({
        ...filtros,
        agrupamento: this.agrupamentoSelecionado(),
      }),
      prioridades: this.dashboardService.obterDistribuicaoPrioridades(filtros),
    })
      .pipe(finalize(() => this.carregando.set(false)))
      .subscribe({
        next: ({ resumo, barras, prioridades }) => {
          this.resumo.set(resumo);
          this.volumeBarras.set(barras);
          this.distribuicaoPrioridades.set(prioridades);
        },
        error: (err) => {
          const mensagem = extrairMensagensErro(err)[0] ?? 'Não foi possível carregar os indicadores.';
          this.erro.set(mensagem);
          this.toast.erro(mensagem);
        },
      });
  }

  protected alturaBarraPercentual(volume: number): number {
    const max = this.maxVolumeBarras();
    if (max <= 0 || volume <= 0) return 4;
    return Math.max(Math.round((volume / max) * 100), 6);
  }

  protected corLegendaPrioridade(prioridade: ItemDistribuicaoPrioridade['prioridade']): string {
    return CORES_PRIORIDADE[prioridade];
  }

  protected formatarDuracao(segundos: number | null | undefined): string {
    if (segundos == null || segundos <= 0) return '—';
    const totalMin = Math.round(segundos / 60);
    if (totalMin < 60) return `${totalMin} min`;
    const horas = Math.floor(totalMin / 60);
    const minutos = totalMin % 60;
    if (horas < 24) return minutos > 0 ? `${horas}h ${minutos}m` : `${horas}h`;
    const dias = Math.floor(horas / 24);
    const horasRest = horas % 24;
    return horasRest > 0 ? `${dias}d ${horasRest}h` : `${dias}d`;
  }

  private recarregarApenasBarras(): void {
    const filtros = this.montarFiltros();
    if (!filtros) return;

    this.carregandoBarras.set(true);
    this.dashboardService
      .obterVolumeBarras({
        ...filtros,
        agrupamento: this.agrupamentoSelecionado(),
      })
      .pipe(finalize(() => this.carregandoBarras.set(false)))
      .subscribe({
        next: (barras) => this.volumeBarras.set(barras),
        error: (err) => {
          const mensagem = extrairMensagensErro(err)[0] ?? 'Erro ao atualizar gráfico de barras.';
          this.toast.erro(mensagem);
        },
      });
  }

  private carregarListasFiltro(): void {
    this.listasService
      .listarCategorias()
      .pipe(catchError(() => of([] as ItemLista[])))
      .subscribe((lista) => this.categorias.set(lista));

    if (!this.ehGestorUnidade()) {
      this.unidadeService
        .listar()
        .pipe(catchError(() => of([] as Unidade[])))
        .subscribe((lista) => this.unidades.set(lista.filter((u) => u.ativo)));
    }
  }

  private montarFiltros(): FiltrosDashboard | null {
    const periodo = this.periodoSelecionado();
    let inicio: string;
    let fim: string;

    if (periodo === 'custom') {
      const ini = this.dataInicioCustom();
      const end = this.dataFimCustom();
      if (!ini || !end) return null;
      const inicioDate = new Date(`${ini}T00:00:00`);
      const fimDate = new Date(`${end}T23:59:59`);
      if (inicioDate > fimDate) {
        this.toast.erro('A data inicial não pode ser posterior à data final.');
        return null;
      }
      inicio = inicioDate.toISOString();
      fim = fimDate.toISOString();
    } else {
      const agora = new Date();
      const dias = Number(periodo);
      const inicioDate = new Date(agora.getTime() - dias * 24 * 60 * 60 * 1000);
      inicio = inicioDate.toISOString();
      fim = agora.toISOString();
    }

    return {
      inicio,
      fim,
      ...(!this.ehGestorUnidade() && this.unidadeSelecionada()
        ? { unidade_id: this.unidadeSelecionada() }
        : {}),
      ...(this.categoriaSelecionada() ? { categoria_id: this.categoriaSelecionada() } : {}),
    };
  }

  private inicializarDatasCustom(): void {
    const hoje = new Date();
    const trintaDias = new Date(hoje.getTime() - 30 * 24 * 60 * 60 * 1000);
    this.dataFimCustom.set(hoje.toISOString().slice(0, 10));
    this.dataInicioCustom.set(trintaDias.toISOString().slice(0, 10));
  }
}
