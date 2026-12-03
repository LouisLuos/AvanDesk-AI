import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { ChamadoService } from '../../../core/services/chamado.service';
import { SolicitanteChamadoService } from '../../../core/services/solicitante-chamado.service';
import { SolicitanteChamadoDetalhe } from '../../../shared/models/solicitante-chamado.model';
import { SolicitanteDetalheChamado } from './solicitante-detalhe-chamado';

describe('SolicitanteDetalheChamado (HU18)', () => {
  let fixture: ComponentFixture<SolicitanteDetalheChamado>;
  let solicitanteService: SolicitanteChamadoService;
  let chamadoService: ChamadoService;

  const mockResolvido: SolicitanteChamadoDetalhe = {
    id: 'chm-900',
    codigo: 'LUM-2026-000900',
    status: 'RESOLVIDO',
    motivo_espera: null,
    descricao: 'Impressora não imprime etiquetas.',
    unidade: { id: 'u1', nome: 'U.01 Centro' },
    categoria: { id: 'c1', nome: 'Impressoras' },
    sistema_equipamento: null,
    responsavel_nome: 'Analista 01',
    aberto_em: '2026-12-02T10:00:00Z',
    resolvido_em: '2026-12-02T11:00:00Z',
    fechado_em: null,
    resolucao: 'Spooler reiniciado e fila limpa.',
    pode_reabrir_ou_confirmar: true,
    mensagens: [
      {
        id: 'm1',
        canal: 'PORTAL',
        direcao: 'ENVIADO',
        conteudo: 'Testa agora por favor.',
        ocorrido_em: '2026-12-02T10:30:00Z',
        autor_nome: 'Analista 01',
      },
    ],
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [SolicitanteDetalheChamado],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: { paramMap: { get: () => 'chm-900' } },
            paramMap: of({ get: () => 'chm-900' }),
          },
        },
      ],
    }).compileComponents();

    solicitanteService = TestBed.inject(SolicitanteChamadoService);
    chamadoService = TestBed.inject(ChamadoService);
    vi.spyOn(chamadoService, 'listarAnexos').mockReturnValue(of([]));
  });

  it('deve exibir conversa, card de solução e confirmar solução fechando o chamado', () => {
    vi.spyOn(solicitanteService, 'detalharMeuChamado').mockReturnValue(of(mockResolvido));
    const confirmarSpy = vi.spyOn(solicitanteService, 'confirmarResolucao').mockReturnValue(
      of({ ...mockResolvido, status: 'FECHADO', fechado_em: '2026-12-02T11:30:00Z' }),
    );

    fixture = TestBed.createComponent(SolicitanteDetalheChamado);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('LUM-2026-000900');
    expect(el.textContent).toContain('Testa agora por favor.');
    expect(el.textContent).toContain('Spooler reiniciado e fila limpa.');

    const btnConfirmar = el.querySelector('#btn-confirmar-solucao') as HTMLButtonElement;
    btnConfirmar.click();
    fixture.detectChanges();

    expect(confirmarSpy).toHaveBeenCalledWith('chm-900');
    expect(el.textContent).toContain('Fechado');
  });
});
