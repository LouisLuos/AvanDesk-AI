import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { AuthService, UsuarioAutenticado } from '../../../core/services/auth.service';
import {
  DashboardResumoHu23,
  DistribuicaoPrioridadesHu23,
  VolumeBarrasHu23,
} from '../../../shared/models/dashboard.model';
import { Unidade } from '../../../shared/models/unidade.model';
import { PainelMetricas } from './painel-metricas';

describe('PainelMetricas (HU23)', () => {
  let fixture: ComponentFixture<PainelMetricas>;
  let http: HttpTestingController;
  let elemento: HTMLElement;
  let usuarioSignal: ReturnType<typeof signal<UsuarioAutenticado | null>>;

  const UNIDADES: Unidade[] = [
    {
      id: 'u-bvg',
      nome: 'U.03 Boa Viagem',
      identificacao: 'LUM-BVG',
      localizacao: 'Rua Boa Viagem, 123',
      atendimento_24h: false,
      ativo: true,
    },
  ];

  const RESUMO_PADRAO: DashboardResumoHu23 = {
    periodo: {
      inicio: '2026-11-02T00:00:00Z',
      fim: '2026-12-02T00:00:00Z',
      unidade_id_efetivo: null,
      unidade_nome_efetivo: null,
    },
    total_em_aberto: 14,
    percentual_resolvido_no_prazo: 87.5,
    total_resolvidos_avaliados: 40,
    total_estourados: 3,
    tempo_medio_primeira_resposta_segundos: 900,
    tempo_medio_resolucao_segundos: 7200,
  };

  const BARRAS_PADRAO: VolumeBarrasHu23 = {
    agrupamento: 'DIARIO',
    total_geral: 20,
    itens: [
      { chave: '2026-12-01', rotulo: '01/12', volume: 12, incidencia_percentual: 60 },
      { chave: '2026-12-02', rotulo: '02/12', volume: 8, incidencia_percentual: 40 },
    ],
  };

  const PRIORIDADES_PADRAO: DistribuicaoPrioridadesHu23 = {
    total_geral: 20,
    itens: [
      { prioridade: 'ALTA', codigo: 'P1', rotulo: 'Alta · P1', quantidade: 4, percentual: 20 },
      { prioridade: 'MEDIA', codigo: 'P2', rotulo: 'Média · P2', quantidade: 10, percentual: 50 },
      { prioridade: 'BAIXA', codigo: 'P3', rotulo: 'Baixa · P3', quantidade: 4, percentual: 20 },
      {
        prioridade: 'SEM_PRIORIDADE',
        codigo: 'SEM_PRIORIDADE',
        rotulo: 'Sem Prioridade',
        quantidade: 2,
        percentual: 10,
      },
    ],
  };

  function configurarTestBed(perfil: 'LIDERANCA_TI' | 'GESTOR_UNIDADE'): void {
    usuarioSignal = signal<UsuarioAutenticado | null>({
      id: 'user-1',
      nome: 'Usuário Teste',
      email: 'teste@lumen.local',
      perfil,
    });

    TestBed.configureTestingModule({
      imports: [PainelMetricas],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: AuthService,
          useValue: { usuario: usuarioSignal.asReadonly() },
        },
      ],
    });

    fixture = TestBed.createComponent(PainelMetricas);
    http = TestBed.inject(HttpTestingController);
    elemento = fixture.nativeElement as HTMLElement;
    fixture.detectChanges();
  }

  afterEach(() => {
    http?.verify();
    TestBed.resetTestingModule();
  });

  function responderInicialLideranca(
    resumo: DashboardResumoHu23 = RESUMO_PADRAO,
    barras: VolumeBarrasHu23 = BARRAS_PADRAO,
    prioridades: DistribuicaoPrioridadesHu23 = PRIORIDADES_PADRAO,
  ): void {
    http.expectOne('/api/v1/categorias').flush({ data: [{ id: 'cat-1', nome: 'Sistema hospitalar' }] });
    http.expectOne('/api/v1/unidades').flush({ data: UNIDADES });
    http.expectOne((req) => req.url === '/api/v1/dashboard/resumo').flush({ data: resumo });
    http.expectOne((req) => req.url === '/api/v1/dashboard/volume-barras').flush({ data: barras });
    http
      .expectOne((req) => req.url === '/api/v1/dashboard/distribuicao-prioridades')
      .flush({ data: prioridades });
    fixture.detectChanges();
  }

  it('deve renderizar os 5 KPIs, gráficos e filtro de unidade para LIDERANCA_TI', () => {
    configurarTestBed('LIDERANCA_TI');
    responderInicialLideranca();

    expect(elemento.querySelector('#kpi-total-aberto')?.textContent?.trim()).toBe('14');
    expect(elemento.querySelector('#kpi-percentual-prazo')?.textContent?.trim()).toBe('87.5%');
    expect(elemento.querySelector('#kpi-total-estourados')?.textContent?.trim()).toBe('3');
    expect(elemento.querySelector('#kpi-tempo-primeira-resposta')?.textContent?.trim()).toBe('15 min');
    expect(elemento.querySelector('#kpi-tempo-resolucao')?.textContent?.trim()).toBe('2h');
    expect(elemento.querySelector('#filtro-unidade-btn')).not.toBeNull();
    expect(elemento.querySelector('#badge-escopo-unidade')).toBeNull();
  });

  it('deve ocultar filtro de unidade e exibir badge da unidade para GESTOR_UNIDADE', () => {
    configurarTestBed('GESTOR_UNIDADE');

    http.expectOne('/api/v1/categorias').flush({ data: [] });
    http.expectNone('/api/v1/unidades');
    http.expectOne((req) => req.url === '/api/v1/dashboard/resumo').flush({
      data: {
        ...RESUMO_PADRAO,
        periodo: {
          ...RESUMO_PADRAO.periodo,
          unidade_id_efetivo: 'u-bvg',
          unidade_nome_efetivo: 'U.03 Boa Viagem',
        },
      },
    });
    http.expectOne((req) => req.url === '/api/v1/dashboard/volume-barras').flush({ data: BARRAS_PADRAO });
    http
      .expectOne((req) => req.url === '/api/v1/dashboard/distribuicao-prioridades')
      .flush({ data: PRIORIDADES_PADRAO });
    fixture.detectChanges();

    expect(elemento.querySelector('#filtro-unidade-btn')).toBeNull();
    expect(elemento.querySelector('#badge-escopo-unidade')?.textContent?.trim()).toBe('U.03 Boa Viagem');
  });

  it('deve exibir empty states quando não houver chamados para o filtro', () => {
    configurarTestBed('LIDERANCA_TI');
    responderInicialLideranca(
      { ...RESUMO_PADRAO, total_em_aberto: 0, total_estourados: 0, total_resolvidos_avaliados: 0 },
      { agrupamento: 'DIARIO', total_geral: 0, itens: [] },
      { total_geral: 0, itens: PRIORIDADES_PADRAO.itens.map((i) => ({ ...i, quantidade: 0, percentual: 0 })) },
    );

    expect(elemento.querySelector('#empty-grafico-barras')).not.toBeNull();
    expect(elemento.querySelector('#empty-grafico-rosca')).not.toBeNull();
  });
});
