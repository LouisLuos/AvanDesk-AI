import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { AuthService } from '../../../core/services/auth.service';
import { AnalistaService } from '../../../core/services/analista.service';
import { ChamadoService } from '../../../core/services/chamado.service';
import { ToastService } from '../../../core/services/toast.service';
import {
  ChamadoDetalhe,
  ChamadoDetalheApiResponse,
  ChamadoResumo,
  EscalonamentoApiResponse,
  EscalonamentoDetalhe,
  FilaChamados,
  STATUS_CHAMADO,
  StatusChamado,
  CodigoItemVerificacao,
  VerificacaoEncerramento,
} from '../../../shared/models/chamado.model';
import {
  calcularMinutosEmTerceiros,
  formatarDataHoraLocal,
  mapearChamadoDetalhe,
} from '../../../shared/utils/chamado-detalhe.mapper';
import { DetalheChamado } from './detalhe-chamado';

describe('DetalheChamado Component & Integração HU02 / HU05', () => {
  let component: DetalheChamado;
  let fixture: ComponentFixture<DetalheChamado>;
  let chamadoService: ChamadoService;
  let toastService: ToastService;
  let httpMock: HttpTestingController;

  const mockDetalhe: ChamadoDetalhe = {
    id: 'chm-127',
    codigo: 'LUM-2026-000127',
    titulo: 'Impressora de etiquetas parada na coleta',
    descricao: 'Impressora de etiquetas da coleta parou de imprimir.',
    unidade: { id: 'u-1', nome: 'U.03 Boa Viagem' },
    solicitante: {
      nome: 'Mariana Alves',
      contato: '+5581988771234',
      telefoneMascarado: '+55 81 9****-1234',
    },
    canal_origem: 'LIGACAO',
    status: 'EM_ATENDIMENTO',
    prioridade: 'ALTA',
    categoria: 'Equipamento de apoio',
    sistema: 'Impressora de etiquetas',
    responsavel: { id: 'r-1', nome: 'Ana Souza' },
    aberto_em: '07/10/2026 · 10:02',
    primeira_resposta_em: '10:04',
    evidencias: [{ id: 'ev-1', nome: 'erro.png', enviadoAs: '10:03' }],
    historico: [
      {
        id: 'h-1',
        tipo: 'CHAMADO_ABERTO',
        titulo: 'Chamado aberto via Ligação',
        hora: '10:02',
        dataCompleta: '07/10/2026 10:02',
        estiloDot: 'bg-[#94a3b8]',
      },
    ],
    slaItens: [
      {
        etapa: 'Triagem',
        meta: '15 min',
        situacaoTexto: 'Cumprida em 3 min',
        progresso: 100,
        estiloBarra: 'bg-[#22c55e]',
      },
    ],
    pausasMinutos: 0,
    tempoTerceirosMinutos: 0,
    relatosVinculados: [],
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [DetalheChamado],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              paramMap: {
                get: (key: string) => (key === 'id' ? 'chm-127' : null),
              },
            },
          },
        },
      ],
    }).compileComponents();

    chamadoService = TestBed.inject(ChamadoService);
    toastService = TestBed.inject(ToastService);
    httpMock = TestBed.inject(HttpTestingController);
    vi.spyOn(chamadoService, 'listarAnexos').mockReturnValue(of([]));
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('deve carregar e exibir os dados do chamado', () => {
    vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of(mockDetalhe));

    fixture = TestBed.createComponent(DetalheChamado);
    component = fixture.componentInstance;
    fixture.detectChanges();

    expect(chamadoService.buscarPorId).toHaveBeenCalledWith('chm-127');
    expect(component['chamado']()?.codigo).toBe('LUM-2026-000127');
    expect(component['carregando']()).toBe(false);

    const elemento = fixture.nativeElement as HTMLElement;
    expect(elemento.textContent).toContain('LUM-2026-000127');
    expect(elemento.textContent).toContain('U.03 Boa Viagem');
    expect(elemento.textContent).toContain('+55 81 9****-1234');
    expect(elemento.textContent).toContain('Ana Souza');
  });

  it('deve exibir "Não atribuído" quando responsavel for nulo sem gerar exceções na UI (HU05)', () => {
    const chamadoSemResponsavel: ChamadoDetalhe = {
      ...mockDetalhe,
      responsavel: null,
      status: 'AGUARDANDO',
      motivo_espera: 'FORNECEDOR',
    };
    vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of(chamadoSemResponsavel));

    fixture = TestBed.createComponent(DetalheChamado);
    component = fixture.componentInstance;
    fixture.detectChanges();

    const elemento = fixture.nativeElement as HTMLElement;
    const ddResponsavel = elemento.querySelector('#valor-responsavel-chamado');
    expect(ddResponsavel?.textContent?.trim()).toBe('Não atribuído');
    expect(elemento.querySelector('#badge-motivo-espera')?.textContent).toContain(
      'Fornecedor externo',
    );
  });

  it('deve validar rótulos, cores e badges para todos os 9 status possíveis do domínio (HU05)', () => {
    vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of(mockDetalhe));

    fixture = TestBed.createComponent(DetalheChamado);
    component = fixture.componentInstance;
    fixture.detectChanges();

    const todosOs9Status: StatusChamado[] = [
      'ABERTO',
      'EM_TRIAGEM',
      'EM_ATENDIMENTO',
      'AGUARDANDO',
      'RESOLVIDO',
      'REABERTO',
      'FECHADO',
      'CANCELADO',
      'MESCLADO',
    ];

    expect(STATUS_CHAMADO).toHaveLength(9);

    for (const status of todosOs9Status) {
      const rotulo = component['rotuloStatus'](status);
      const estilo = component['estiloStatus'](status);
      expect(rotulo).toBeTruthy();
      expect(rotulo).not.toBe(status);
      expect(estilo).toContain('bg-');
      expect(estilo).toContain('text-');
    }
  });

  it('deve conectar ChamadoService.buscarPorId() à API real, ordenar linha do tempo e juntar contatos (HU02)', () => {
    const idReal = '123e4567-e89b-12d3-a456-426614174000';
    const payloadBackend: ChamadoDetalheApiResponse = {
      id: idReal,
      codigo: 'LUM-2026-000001',
      status: 'ABERTO',
      motivo_espera: null,
      descricao: 'Tomógrafo da sala 2 sem comunicação com o PACS.\nExames urgentes na fila.',
      canal_origem: 'WHATSAPP',
      unidade: { id: 'u-1', nome: 'U.03 Boa Viagem' },
      categoria: { id: 'cat-1', nome: 'Sistema hospitalar' },
      sistema_equipamento: { id: 'sis-1', nome: 'Portal de resultados' },
      solicitante: { nome: 'Dr. Roberto Mendes', contato: '+5581999887766' },
      responsavel: null,
      prioridade: null,
      aberto_em: '2026-10-29T12:00:00Z',
      primeira_resposta_em: null,
      origem_dado: 'TESTE',
      registros_contato: [
        {
          id: 'cnt-2',
          canal: 'LIGACAO',
          direcao: 'RECEBIDO',
          conteudo: 'Solicitante ligou reforçando urgência na sala 2.',
          ocorrido_em: '2026-10-29T12:15:00Z',
          solicitante: { nome: 'Dr. Roberto Mendes', contato: '+5581999887766' },
          registrado_por: 'Analista Dev Um',
        },
        {
          id: 'cnt-1',
          canal: 'WHATSAPP',
          direcao: 'RECEBIDO',
          conteudo: 'Tomógrafo da sala 2 sem comunicação com o PACS.',
          ocorrido_em: '2026-10-29T12:00:00Z',
          solicitante: { nome: 'Dr. Roberto Mendes', contato: '+5581999887766' },
          registrado_por: 'Analista Dev Um',
        },
      ],
      historico: [
        // Enviado propositalmente fora de ordem para testar a ordenação cronológica estrita
        {
          id_evento: 'ev-2',
          tipo: 'REGISTRO_DE_CONTATO_RECEBIDO',
          data: '2026-10-29T12:15:00Z',
          autor: 'Analista Dev Um',
          detalhes: { registro_contato_id: 'cnt-2' },
        },
        {
          id_evento: 'ev-1',
          tipo: 'CHAMADO_ABERTO',
          data: '2026-10-29T12:00:00Z',
          autor: 'Analista Dev Um',
          detalhes: { canal: 'WHATSAPP' },
        },
      ],
    };

    let resultado: ChamadoDetalhe | undefined;
    chamadoService.buscarPorId(idReal).subscribe((res) => (resultado = res));

    const req = httpMock.expectOne((r) => r.url.endsWith(`/chamados/${idReal}`) && r.method === 'GET');
    req.flush({
      status_code: 200,
      message: 'Detalhes do chamado recuperados',
      data: payloadBackend,
      errors: null,
    });

    expect(resultado).toBeDefined();
    expect(resultado!.codigo).toBe('LUM-2026-000001');
    expect(resultado!.titulo).toBe('Tomógrafo da sala 2 sem comunicação com o PACS.');
    expect(resultado!.categoria).toBe('Sistema hospitalar');
    expect(resultado!.sistema).toBe('Portal de resultados');
    expect(resultado!.solicitante.telefoneMascarado).toBe('+55 81 9****-7766');
    expect(resultado!.responsavel).toBeNull();

    // Verifica ordenação cronológica estrita (ev-1 às 12:00 UTC antes de ev-2 às 12:15 UTC)
    expect(resultado!.historico).toHaveLength(2);
    expect(resultado!.historico[0].id).toBe('ev-1');
    expect(resultado!.historico[0].titulo).toBe('Chamado aberto via WhatsApp');
    expect(resultado!.historico[1].id).toBe('ev-2');
    expect(resultado!.historico[1].titulo).toContain('Contato registrado via Ligação');
    expect(resultado!.historico[1].descricao).toContain(
      'Solicitante ligou reforçando urgência na sala 2.',
    );

    // Verifica ordenação e mapeamento dos registros de contato associados
    expect(resultado!.registrosContato).toHaveLength(2);
    expect(resultado!.registrosContato![0].id).toBe('cnt-1');
    expect(resultado!.registrosContato![1].id).toBe('cnt-2');

    // Verifica conversão de timestamp UTC para o fuso local do navegador
    const dataLocalEsperada = formatarDataHoraLocal('2026-10-29T12:00:00Z');
    expect(resultado!.aberto_em).toBe(dataLocalEsperada);
    expect(resultado!.historico[0].dataCompleta).toBe(dataLocalEsperada);
  });

  it('deve exibir mensagem de erro ao falhar na busca', () => {
    vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(
      throwError(() => new Error('Erro 404')),
    );

    fixture = TestBed.createComponent(DetalheChamado);
    component = fixture.componentInstance;
    fixture.detectChanges();

    expect(component['erro']()).toBe('Não foi possível carregar os detalhes do chamado.');
    const elemento = fixture.nativeElement as HTMLElement;
    expect(elemento.textContent).toContain('Não foi possível carregar os detalhes do chamado.');
  });

  it('deve disparar toast informativo ao clicar em ações de levas futuras', () => {
    vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of(mockDetalhe));
    const toastSpy = vi.spyOn(toastService, 'info');

    fixture = TestBed.createComponent(DetalheChamado);
    component = fixture.componentInstance;
    fixture.detectChanges();

    component['acaoNaoDisponivel']('Avaliar prioridade', 'Leva 2 (HU04)');
    expect(toastSpy).toHaveBeenCalledWith(
      'Ação "Avaliar prioridade" planejada para a Leva 2 (HU04).',
    );
  });

  it('deve assumir o chamado com sucesso e disparar toast (HU12)', () => {
    const authService = TestBed.inject(AuthService);
    vi.spyOn(authService, 'usuario').mockReturnValue({
      id: '00000000-0000-0000-0000-0000000000a1',
      nome: 'Analista Dev Um',
      email: 'analista1@lumen.local',
      perfil: 'ANALISTA_SUPORTE',
    });

    vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of({ ...mockDetalhe, responsavel: null }));
    const atribuirSpy = vi.spyOn(chamadoService, 'atribuirResponsavel').mockReturnValue(of({
      ...mockDetalhe,
      responsavel: { id: '00000000-0000-0000-0000-0000000000a1', nome: 'Analista Dev Um' }
    }));
    const toastSpy = vi.spyOn(toastService, 'sucesso');

    fixture = TestBed.createComponent(DetalheChamado);
    component = fixture.componentInstance;
    fixture.detectChanges();

    component['assumirChamado']();

    expect(atribuirSpy).toHaveBeenCalled();
    expect(toastSpy).toHaveBeenCalledWith('Você assumiu o chamado com sucesso!');
    expect(component['chamado']()?.responsavel?.nome).toBe('Analista Dev Um');
  });

  it('deve abrir modal de cancelamento para chamados em ABERTO ou EM_TRIAGEM (HU12)', () => {
    vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of({ ...mockDetalhe, status: 'ABERTO' }));

    fixture = TestBed.createComponent(DetalheChamado);
    component = fixture.componentInstance;
    fixture.detectChanges();

    component['abrirModalCancelamento']();

    expect(component['modalStatusAberto']()).toBe(true);
    expect(component['statusSelecionado']()).toBe('CANCELADO');
  });

  it('deve alterar status para CANCELADO com justificativa via alterarStatus (HU12)', () => {
    vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of({ ...mockDetalhe, status: 'ABERTO' }));
    const alterarSpy = vi.spyOn(chamadoService, 'alterarStatus').mockReturnValue(of({
      ...mockDetalhe,
      status: 'CANCELADO'
    }));
    const toastSpy = vi.spyOn(toastService, 'sucesso');

    fixture = TestBed.createComponent(DetalheChamado);
    component = fixture.componentInstance;
    fixture.detectChanges();

    component['abrirModalCancelamento']();
    component['atualizarMotivoCancelamento']('Chamado duplicado pelo solicitante');
    component['confirmarAlteracaoStatus']();

    expect(alterarSpy).toHaveBeenCalledWith('chm-127', expect.objectContaining({
      status: 'CANCELADO',
      motivo_cancelamento: 'Chamado duplicado pelo solicitante'
    }));
    expect(toastSpy).toHaveBeenCalledWith('Status alterado para "Cancelado" com sucesso!');
    expect(component['modalStatusAberto']()).toBe(false);
  });

  it('deve exibir a seção "Registrar Nova Mensagem / Contato" na tela de detalhes (RN16 / US)', () => {
    vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of(mockDetalhe));

    fixture = TestBed.createComponent(DetalheChamado);
    component = fixture.componentInstance;
    fixture.detectChanges();

    const elemento = fixture.nativeElement as HTMLElement;
    const tituloSecao = elemento.querySelector('#secao-registrar-contato-titulo');
    expect(tituloSecao?.textContent).toContain('Registrar Nova Mensagem / Contato');
    expect(elemento.textContent).toContain('WhatsApp');
    expect(elemento.textContent).toContain('Recebido do solicitante');
    expect(elemento.textContent).toContain('Proibição de Dados Clínicos & LGPD');
  });

  it('deve validar e registrar nova mensagem/contato com sucesso atualizando a timeline imediatamente (RN16 / US)', () => {
    vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of(mockDetalhe));

    const mockDetalheAtualizado: ChamadoDetalhe = {
      ...mockDetalhe,
      registrosContato: [
        {
          id: 'contato-novo-1',
          canal: 'WHATSAPP',
          direcao: 'RECEBIDO',
          conteudo: 'Impressora voltou a apresentar mensagem de atolamento.',
          dataHoraLocal: '07/10/2026 10:15',
          solicitanteNome: 'Mariana Alves',
          solicitanteContato: '+55 81 9****-1234',
          registradoPor: 'Ana Souza',
        },
      ],
      historico: [
        ...mockDetalhe.historico,
        {
          id: 'h-2',
          tipo: 'REGISTRO_DE_CONTATO_RECEBIDO',
          titulo: 'Contato registrado via WhatsApp (Mariana Alves)',
          descricao: '"Impressora voltou a apresentar mensagem de atolamento." · Registrado por Ana Souza',
          hora: '10:15',
          dataCompleta: '07/10/2026 10:15',
          estiloDot: 'bg-[#2d5bff]',
        },
      ],
    };

    const registrarSpy = vi.spyOn(chamadoService, 'registrarContato').mockReturnValue(of(mockDetalheAtualizado));
    const toastSpy = vi.spyOn(toastService, 'sucesso');

    fixture = TestBed.createComponent(DetalheChamado);
    component = fixture.componentInstance;
    fixture.detectChanges();

    component['selecionarCanalContato']('WHATSAPP');
    component['selecionarDirecaoContato']('RECEBIDO');
    component['atualizarConteudoContato']('Impressora voltou a apresentar mensagem de atolamento.');
    component['registrarNovoContato']();

    expect(registrarSpy).toHaveBeenCalledWith('chm-127', {
      canal: 'WHATSAPP',
      direcao: 'RECEBIDO',
      conteudo: 'Impressora voltou a apresentar mensagem de atolamento.',
    });
    expect(toastSpy).toHaveBeenCalledWith('Mensagem registrada com sucesso na timeline do chamado!');
    expect(component['chamado']()?.registrosContato?.length).toBe(1);
    expect(component['chamado']()?.historico.length).toBe(2);
    expect(component['novoContatoConteudo']()).toBe('');

    fixture.detectChanges();
    const elemento = fixture.nativeElement as HTMLElement;
    expect(elemento.textContent).toContain('Impressora voltou a apresentar mensagem de atolamento.');
    expect(elemento.textContent).toContain('Contato registrado via WhatsApp');
  });

  it('não deve permitir registro com conteúdo vazio (RN16)', () => {
    vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of(mockDetalhe));
    const registrarSpy = vi.spyOn(chamadoService, 'registrarContato');
    const toastSpy = vi.spyOn(toastService, 'erro');

    fixture = TestBed.createComponent(DetalheChamado);
    component = fixture.componentInstance;
    fixture.detectChanges();

    component['atualizarConteudoContato']('   ');
    component['registrarNovoContato']();

    expect(registrarSpy).not.toHaveBeenCalled();
    expect(toastSpy).toHaveBeenCalledWith('Informe o conteúdo da mensagem ou relato do contato.');
    expect(component['erroContato']()).toBe('Informe o conteúdo da mensagem ou relato do contato.');
  });

  it('não deve permitir registro se o chamado estiver encerrado', () => {
    vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of({ ...mockDetalhe, status: 'CANCELADO' }));
    const registrarSpy = vi.spyOn(chamadoService, 'registrarContato');
    const toastSpy = vi.spyOn(toastService, 'info');

    fixture = TestBed.createComponent(DetalheChamado);
    component = fixture.componentInstance;
    fixture.detectChanges();

    component['atualizarConteudoContato']('Tentando adicionar relato');
    component['registrarNovoContato']();

    expect(registrarSpy).not.toHaveBeenCalled();
    expect(toastSpy).toHaveBeenCalledWith('Não é possível registrar contatos em um chamado encerrado.');
  });

  it('deve registrar contato com interlocutor alternativo (RN16)', () => {
    vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of(mockDetalhe));
    const registrarSpy = vi.spyOn(chamadoService, 'registrarContato').mockReturnValue(of(mockDetalhe));

    fixture = TestBed.createComponent(DetalheChamado);
    component = fixture.componentInstance;
    fixture.detectChanges();

    component['alternarOutroSolicitante']();
    expect(component['novoContatoOutroSolicitante']()).toBe(true);

    component['atualizarNomeContato']('Dr. Carlos Plantonista');
    component['atualizarEmailContato']('Carlos.Plantao@Lumen.com.br');
    component['atualizarTelefoneContato']('(81) 98765-4321');
    component['atualizarConteudoContato']('Médico informou urgência no setor de triagem.');
    component['registrarNovoContato']();

    expect(registrarSpy).toHaveBeenCalledWith('chm-127', {
      canal: 'WHATSAPP',
      direcao: 'RECEBIDO',
      conteudo: 'Médico informou urgência no setor de triagem.',
      solicitante: {
        nome: 'Dr. Carlos Plantonista',
        email: 'carlos.plantao@lumen.com.br',
        telefone: '+5581987654321',
      },
    });
  });

  it('deve exigir e-mail válido do interlocutor alternativo (HU16)', () => {
    vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of(mockDetalhe));
    const registrarSpy = vi.spyOn(chamadoService, 'registrarContato').mockReturnValue(of(mockDetalhe));

    fixture = TestBed.createComponent(DetalheChamado);
    component = fixture.componentInstance;
    fixture.detectChanges();

    component['alternarOutroSolicitante']();
    component['atualizarTelefoneContato']('+5581987654321');
    component['atualizarConteudoContato']('Médico informou urgência no setor de triagem.');
    component['registrarNovoContato']();

    expect(registrarSpy).not.toHaveBeenCalled();
    expect(component['erroContato']()).toBe('Informe um e-mail válido do interlocutor.');
  });

  it('deve exibir botão de Resolver para chamados EM_ATENDIMENTO ou AGUARDANDO (HU06)', () => {
    vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of({ ...mockDetalhe, status: 'EM_ATENDIMENTO' }));

    fixture = TestBed.createComponent(DetalheChamado);
    component = fixture.componentInstance;
    fixture.detectChanges();

    const btnResolver = fixture.nativeElement.querySelector('#btn-resolver-chamado');
    expect(btnResolver).not.toBeNull();
    expect(component['podeResolver']()).toBe(true);
  });

  it('não deve exibir botão de Resolver para chamados ABERTO ou ENCERRADOS (HU06)', () => {
    vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of({ ...mockDetalhe, status: 'ABERTO' }));

    fixture = TestBed.createComponent(DetalheChamado);
    component = fixture.componentInstance;
    fixture.detectChanges();

    const btnResolver = fixture.nativeElement.querySelector('#btn-resolver-chamado');
    expect(btnResolver).toBeNull();
    expect(component['podeResolver']()).toBe(false);
  });

  it('não deve permitir resolução em branco ou com menos de 10 caracteres (HU06 / QA)', () => {
    vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of({ ...mockDetalhe, status: 'EM_ATENDIMENTO' }));
    const resolverSpy = vi.spyOn(chamadoService, 'resolver');
    const toastSpy = vi.spyOn(toastService, 'erro');

    fixture = TestBed.createComponent(DetalheChamado);
    component = fixture.componentInstance;
    fixture.detectChanges();

    component['abrirModalResolucao']();
    expect(component['modalResolucaoAberto']()).toBe(true);

    // Tentativa com campo em branco
    component['atualizarResolucaoTexto']('   ');
    expect(component['resolucaoValida']()).toBe(false);
    expect(component['erroResolucao']()).toBe('A descrição da solução é obrigatória.');

    component['confirmarResolucao']();
    expect(resolverSpy).not.toHaveBeenCalled();
    expect(toastSpy).toHaveBeenCalledWith('Preencha a descrição da solução detalhadamente (mínimo 10 caracteres).');

    // Tentativa com menos de 10 caracteres
    component['atualizarResolucaoTexto']('Curto');
    expect(component['resolucaoValida']()).toBe(false);
    expect(component['erroResolucao']()).toBe('A solução deve conter no mínimo 10 caracteres.');

    component['confirmarResolucao']();
    expect(resolverSpy).not.toHaveBeenCalled();
  });

  it('deve selecionar sugestão de causa raiz e alternar possível recorrência (HU06)', () => {
    vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of({ ...mockDetalhe, status: 'EM_ATENDIMENTO' }));

    fixture = TestBed.createComponent(DetalheChamado);
    component = fixture.componentInstance;
    fixture.detectChanges();

    component['abrirModalResolucao']();
    component['selecionarSugestaoCausaRaiz']('Falha de hardware');
    expect(component['causaRaizTexto']()).toBe('Falha de hardware');

    component['alternarPossivelRecorrencia'](true);
    expect(component['possivelRecorrenciaCheck']()).toBe(true);
  });

  it('deve resolver o chamado com sucesso, atualizar estado e fechar o modal (HU06)', () => {
    vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of({ ...mockDetalhe, status: 'EM_ATENDIMENTO' }));
    const resolvidoMock: ChamadoDetalhe = {
      ...mockDetalhe,
      status: 'RESOLVIDO',
      resolvido_em: '07/10/2026 · 10:45',
      resolucao: 'Cabo de rede substituído e porta do switch reconfigurada.',
      causa_raiz: 'Instabilidade de rede / conectividade',
      possivel_recorrencia: true,
    };
    const resolverSpy = vi.spyOn(chamadoService, 'resolver').mockReturnValue(of(resolvidoMock));
    const toastSpy = vi.spyOn(toastService, 'sucesso');

    fixture = TestBed.createComponent(DetalheChamado);
    component = fixture.componentInstance;
    fixture.detectChanges();

    component['abrirModalResolucao']();
    component['atualizarResolucaoTexto']('Cabo de rede substituído e porta do switch reconfigurada.');
    component['selecionarSugestaoCausaRaiz']('Instabilidade de rede / conectividade');
    component['alternarPossivelRecorrencia'](true);

    component['confirmarResolucao']();

    expect(resolverSpy).toHaveBeenCalledWith('chm-127', {
      resolucao: 'Cabo de rede substituído e porta do switch reconfigurada.',
      causa_raiz: 'Instabilidade de rede / conectividade',
      causaRaiz: 'Instabilidade de rede / conectividade',
      possivel_recorrencia: true,
      possivelRecorrencia: true,
    });
    expect(toastSpy).toHaveBeenCalledWith('Chamado resolvido com sucesso!');
    expect(component['modalResolucaoAberto']()).toBe(false);
    expect(component['chamado']()?.status).toBe('RESOLVIDO');
    expect(component['chamado']()?.resolucao).toContain('Cabo de rede');
  });

  it('deve exibir o card de solução no cabeçalho quando o status for RESOLVIDO (HU06)', () => {
    const resolvidoMock: ChamadoDetalhe = {
      ...mockDetalhe,
      status: 'RESOLVIDO',
      resolvido_em: '07/10/2026 · 10:45',
      resolucao: 'Substituição do cartucho de etiquetas e teste de calibração.',
      causa_raiz: 'Falha de hardware',
      possivel_recorrencia: true,
    };
    vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of(resolvidoMock));

    fixture = TestBed.createComponent(DetalheChamado);
    component = fixture.componentInstance;
    fixture.detectChanges();

    const card = fixture.nativeElement.querySelector('#card-resolucao-chamado');
    expect(card).not.toBeNull();
    expect(card?.textContent).toContain('Substituição do cartucho de etiquetas');
    expect(card?.textContent).toContain('Falha de hardware');

    const badgeRecorrencia = fixture.nativeElement.querySelector('#badge-alerta-recorrencia');
    expect(badgeRecorrencia).not.toBeNull();
    expect(badgeRecorrencia?.textContent).toContain('Alerta de Reincidência');

    const badgeResolvidoEm = fixture.nativeElement.querySelector('#badge-resolvido-em');
    expect(badgeResolvidoEm).not.toBeNull();
    expect(badgeResolvidoEm?.textContent).toContain('07/10/2026 · 10:45');
  });

  describe('Escalonamento para fornecedor (HU07)', () => {
    const escalonamentoAberto: EscalonamentoDetalhe = {
      id: 'esc-1',
      fornecedor: 'TechPrint Suprimentos',
      protocoloExterno: 'TP-48213',
      observacao: 'Impressora parou após queda de energia.',
      enviadoEm: '07/10/2026 10:20',
      enviadoPor: 'Ana Souza',
      retorno: null,
      retornoEm: null,
      retornoRegistradoPor: null,
      aberto: true,
    };

    const aguardandoFornecedor: ChamadoDetalhe = {
      ...mockDetalhe,
      status: 'AGUARDANDO',
      motivo_espera: 'FORNECEDOR',
      escalonamentos: [escalonamentoAberto],
    };

    function criar(detalhe: ChamadoDetalhe): HTMLElement {
      vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of(detalhe));
      fixture = TestBed.createComponent(DetalheChamado);
      component = fixture.componentInstance;
      fixture.detectChanges();
      return fixture.nativeElement as HTMLElement;
    }

    it('mostra o botão de escalar só para chamado Em Atendimento, com responsável e sem escalonamento aberto', () => {
      expect(criar(mockDetalhe).querySelector('#btn-escalar-fornecedor')).not.toBeNull();
    });

    it('esconde o botão de escalar sem responsável, fora de Em Atendimento ou com escalonamento aberto', () => {
      expect(criar({ ...mockDetalhe, responsavel: null }).querySelector('#btn-escalar-fornecedor')).toBeNull();
      expect(criar({ ...mockDetalhe, status: 'EM_TRIAGEM' }).querySelector('#btn-escalar-fornecedor')).toBeNull();
      expect(criar(aguardandoFornecedor).querySelector('#btn-escalar-fornecedor')).toBeNull();
    });

    it('abre o modal com o aviso de que o analista continua responsável (RN07)', () => {
      const elemento = criar(mockDetalhe);
      (elemento.querySelector('#btn-escalar-fornecedor') as HTMLButtonElement).click();
      fixture.detectChanges();

      expect(component['modalEscalarAberto']()).toBe(true);
      expect(elemento.querySelector('#modal-escalar-titulo')?.textContent).toContain('Escalar para fornecedor');
      expect(elemento.querySelector('#aviso-rn07')?.textContent).toContain('Você continua responsável');
    });

    it('não escala sem fornecedor ou sem descrição', () => {
      criar(mockDetalhe);
      const escalarSpy = vi.spyOn(chamadoService, 'escalar');
      const toastSpy = vi.spyOn(toastService, 'erro');

      component['abrirModalEscalar']();
      component['atualizarFornecedor']('   ');
      component['atualizarObservacaoFornecedor']('Descrição do problema.');
      component['confirmarEscalonamento']();

      expect(escalarSpy).not.toHaveBeenCalled();
      expect(component['erroFornecedor']()).toBe('Informe o fornecedor externo.');
      expect(toastSpy).toHaveBeenCalledWith('Preencha o fornecedor e a descrição para o fornecedor.');

      component['atualizarFornecedor']('TechPrint Suprimentos');
      component['atualizarObservacaoFornecedor']('');
      component['confirmarEscalonamento']();

      expect(escalarSpy).not.toHaveBeenCalled();
      expect(component['erroObservacaoFornecedor']()).toBe('Descreva o problema para o fornecedor.');
    });

    it('escala com sucesso, sem enviar protocolo vazio, e fecha o modal', () => {
      criar(mockDetalhe);
      const escalarSpy = vi.spyOn(chamadoService, 'escalar').mockReturnValue(of(aguardandoFornecedor));
      const toastSpy = vi.spyOn(toastService, 'sucesso');

      component['abrirModalEscalar']();
      component['atualizarFornecedor']('  TechPrint Suprimentos ');
      component['atualizarProtocoloExterno']('   ');
      component['atualizarObservacaoFornecedor']('Impressora parou após queda de energia.');
      component['confirmarEscalonamento']();

      expect(escalarSpy).toHaveBeenCalledWith('chm-127', {
        fornecedor: 'TechPrint Suprimentos',
        observacao: 'Impressora parou após queda de energia.',
      });
      expect(toastSpy).toHaveBeenCalledWith('Chamado escalado para TechPrint Suprimentos.');
      expect(component['modalEscalarAberto']()).toBe(false);
      expect(component['chamado']()?.status).toBe('AGUARDANDO');
    });

    it('envia o protocolo do fornecedor quando informado', () => {
      criar(mockDetalhe);
      const escalarSpy = vi.spyOn(chamadoService, 'escalar').mockReturnValue(of(aguardandoFornecedor));

      component['abrirModalEscalar']();
      component['atualizarFornecedor']('TechPrint Suprimentos');
      component['atualizarProtocoloExterno'](' TP-48213 ');
      component['atualizarObservacaoFornecedor']('Impressora parou.');
      component['confirmarEscalonamento']();

      expect(escalarSpy).toHaveBeenCalledWith('chm-127', {
        fornecedor: 'TechPrint Suprimentos',
        observacao: 'Impressora parou.',
        protocolo_externo: 'TP-48213',
      });
    });

    it('mostra a mensagem da API e mantém o modal aberto quando o escalonamento falha', () => {
      criar(mockDetalhe);
      vi.spyOn(chamadoService, 'escalar').mockReturnValue(
        throwError(
          () =>
            new HttpErrorResponse({
              status: 422,
              error: { message: 'Atribua um responsável antes de escalar o chamado.' },
            }),
        ),
      );
      const toastSpy = vi.spyOn(toastService, 'erro');

      component['abrirModalEscalar']();
      component['atualizarFornecedor']('TechPrint Suprimentos');
      component['atualizarObservacaoFornecedor']('Impressora parou.');
      component['confirmarEscalonamento']();

      expect(toastSpy).toHaveBeenCalledWith('Atribua um responsável antes de escalar o chamado.');
      expect(component['modalEscalarAberto']()).toBe(true);
    });

    it('mostra o card do escalonamento aberto com fornecedor e protocolo', () => {
      const card = criar(aguardandoFornecedor).querySelector('#card-escalonamento');

      expect(card).not.toBeNull();
      expect(card?.textContent).toContain('Aguardando fornecedor');
      expect(card?.textContent).toContain('TechPrint Suprimentos');
      expect(card?.textContent).toContain('TP-48213');
      expect(card?.querySelector('#btn-registrar-retorno')).not.toBeNull();
    });

    it('enquanto aguarda o fornecedor, não oferece Resolver nem Alterar status', () => {
      const elemento = criar(aguardandoFornecedor);

      expect(component['aguardandoFornecedor']()).toBe(true);
      expect(elemento.querySelector('#btn-resolver-chamado')).toBeNull();
      expect(elemento.querySelector('#btn-alterar-status')).toBeNull();
    });

    it('o modal de status não oferece mais o motivo Fornecedor', () => {
      const elemento = criar(mockDetalhe);
      component['abrirModalStatus']();
      fixture.detectChanges();

      expect(component['statusSelecionado']()).toBe('AGUARDANDO');
      expect(elemento.querySelector('#motivo-fornecedor')).toBeNull();
      expect(elemento.querySelector('#dica-escalar-fornecedor')).not.toBeNull();
    });

    it('não registra retorno vazio', () => {
      criar(aguardandoFornecedor);
      const retornoSpy = vi.spyOn(chamadoService, 'registrarRetornoFornecedor');

      component['abrirModalRetorno']();
      component['atualizarRetornoTexto']('  ');
      component['confirmarRetorno']();

      expect(retornoSpy).not.toHaveBeenCalled();
      expect(component['erroRetorno']()).toBe('Descreva o retorno do fornecedor.');
    });

    it('registra o retorno do escalonamento aberto e o chamado volta para Em Atendimento', () => {
      criar(aguardandoFornecedor);
      const retornado: ChamadoDetalhe = {
        ...mockDetalhe,
        status: 'EM_ATENDIMENTO',
        motivo_espera: null,
        escalonamentos: [
          {
            ...escalonamentoAberto,
            aberto: false,
            retorno: 'Placa trocada.',
            retornoEm: '07/10/2026 11:00',
            retornoRegistradoPor: 'Ana Souza',
          },
        ],
      };
      const retornoSpy = vi
        .spyOn(chamadoService, 'registrarRetornoFornecedor')
        .mockReturnValue(of(retornado));
      const toastSpy = vi.spyOn(toastService, 'sucesso');

      component['abrirModalRetorno']();
      component['atualizarRetornoTexto'](' Placa trocada. ');
      component['confirmarRetorno']();
      fixture.detectChanges();

      expect(retornoSpy).toHaveBeenCalledWith('chm-127', 'esc-1', { retorno: 'Placa trocada.' });
      expect(toastSpy).toHaveBeenCalledWith(
        'Retorno do fornecedor registrado. O chamado voltou para Em Atendimento.',
      );
      expect(component['modalRetornoAberto']()).toBe(false);
      const card = (fixture.nativeElement as HTMLElement).querySelector('#card-escalonamento');
      expect(card?.textContent).toContain('Retorno recebido');
      expect(card?.textContent).toContain('Placa trocada.');
      expect(card?.querySelector('#btn-registrar-retorno')).toBeNull();
    });

    it('chama POST /escalonamentos e PATCH /escalonamentos/{id}/retorno no backend', () => {
      chamadoService
        .escalar('chm-127', { fornecedor: 'TechPrint Suprimentos', observacao: 'Impressora parou.' })
        .subscribe();
      const reqEscalar = httpMock.expectOne(
        (r) => r.url.endsWith('/chamados/chm-127/escalonamentos') && r.method === 'POST',
      );
      expect(reqEscalar.request.body).toEqual({
        fornecedor: 'TechPrint Suprimentos',
        observacao: 'Impressora parou.',
      });
      reqEscalar.flush({ status_code: 201, message: 'ok', data: aguardandoFornecedor, errors: null });

      chamadoService.registrarRetornoFornecedor('chm-127', 'esc-1', { retorno: 'Placa trocada.' }).subscribe();
      const reqRetorno = httpMock.expectOne(
        (r) => r.url.endsWith('/chamados/chm-127/escalonamentos/esc-1/retorno') && r.method === 'PATCH',
      );
      expect(reqRetorno.request.body).toEqual({ retorno: 'Placa trocada.' });
      reqRetorno.flush({ status_code: 200, message: 'ok', data: mockDetalhe, errors: null });
    });

    it('converte os escalonamentos da API e soma o tempo em terceiros (M05)', () => {
      const escalonamentosApi: EscalonamentoApiResponse[] = [
        {
          id: 'esc-1',
          fornecedor: 'TechPrint Suprimentos',
          protocolo_externo: 'TP-48213',
          observacao: null,
          enviado_em: '2026-10-07T13:00:00Z',
          enviado_por: 'Ana Souza',
          responsavel: { id: 'r-1', nome: 'Ana Souza' },
          retorno: 'Placa trocada.',
          retorno_em: '2026-10-07T14:30:00Z',
          retorno_registrado_por: 'Ana Souza',
          aberto: false,
        },
        {
          id: 'esc-2',
          fornecedor: 'MedSoft',
          enviado_em: '2026-10-07T15:00:00Z',
          enviado_por: 'Ana Souza',
          responsavel: { id: 'r-1', nome: 'Ana Souza' },
          aberto: true,
        },
      ];

      expect(calcularMinutosEmTerceiros(escalonamentosApi, new Date('2026-10-07T15:20:00Z'))).toBe(110);

      const detalhe = mapearChamadoDetalhe({
        id: 'c-1',
        codigo: 'LUM-2026-000001',
        status: 'AGUARDANDO',
        motivo_espera: 'FORNECEDOR',
        descricao: 'Impressora parada.',
        canal_origem: 'LIGACAO',
        unidade: { id: 'u-1', nome: 'U.03 Boa Viagem' },
        categoria: null,
        solicitante: { contato: '+5581988771234' },
        responsavel: { id: 'r-1', nome: 'Ana Souza' },
        prioridade: null,
        aberto_em: '2026-10-07T12:00:00Z',
        registros_contato: [],
        escalonamentos: escalonamentosApi,
        historico: [],
      });

      expect(detalhe.escalonamentos).toHaveLength(2);
      expect(detalhe.escalonamentos![0]).toMatchObject({
        fornecedor: 'TechPrint Suprimentos',
        protocoloExterno: 'TP-48213',
        retorno: 'Placa trocada.',
        retornoEm: formatarDataHoraLocal('2026-10-07T14:30:00Z'),
        aberto: false,
      });
      expect(detalhe.escalonamentos![1]).toMatchObject({ protocoloExterno: null, retornoEm: null, aberto: true });
    });
  });

  describe('Triagem e Priorização pela Matriz 3D (HU04)', () => {
    beforeEach(() => {
      vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of(mockDetalhe));
      fixture = TestBed.createComponent(DetalheChamado);
      component = fixture.componentInstance;
      fixture.detectChanges();
    });

    it('deve calcular a prioridade sugerida em tempo real', () => {
      // 1 + 1 + 1 = 3 -> BAIXA
      component['selecionarSeveridade'](1);
      component['selecionarUrgencia'](1);
      component['selecionarImpacto'](1);
      expect(component['prioridadeSugerida']()).toBe('BAIXA');

      // 2 + 2 + 2 = 6 -> MEDIA (faixa 6 a 7)
      component['selecionarSeveridade'](2);
      component['selecionarUrgencia'](2);
      component['selecionarImpacto'](2);
      expect(component['prioridadeSugerida']()).toBe('MEDIA');

      // 3 + 3 + 2 = 8 -> ALTA (faixa 8 a 9)
      component['selecionarSeveridade'](3);
      component['selecionarUrgencia'](3);
      component['selecionarImpacto'](2);
      expect(component['prioridadeSugerida']()).toBe('ALTA');
    });

    it('deve identificar divergência e validar justificativa', () => {
      component['selecionarSeveridade'](1);
      component['selecionarUrgencia'](1);
      component['selecionarImpacto'](1); // Sugerida: BAIXA

      // Sem override manual -> sem divergência
      expect(component['temDivergencia']()).toBe(false);
      expect(component['justificativaValida']()).toBe(true);

      // Override para ALTA -> divergência ativa
      component['selecionarPrioridadeFinal']('ALTA');
      expect(component['temDivergencia']()).toBe(true);
      expect(component['justificativaValida']()).toBe(false);

      // Justificativa curta (< 10) -> inválida
      component['justificativaPrioridade'].set('Curta');
      expect(component['justificativaValida']()).toBe(false);

      // Justificativa válida (>= 10) -> válida
      component['justificativaPrioridade'].set('Justificativa válida com mais de 10 caracteres');
      expect(component['justificativaValida']()).toBe(true);
    });

    it('deve chamar chamadoService.definirPrioridade com o payload correto', () => {
      const definirSpy = vi.spyOn(chamadoService, 'definirPrioridade').mockReturnValue(of({
        ...mockDetalhe,
        prioridade: 'MEDIA',
      }));
      const toastSpy = vi.spyOn(toastService, 'sucesso');

      component['selecionarSeveridade'](2);
      component['selecionarUrgencia'](2);
      component['selecionarImpacto'](2);
      component['selecionarPrioridadeFinal']('MEDIA');

      component['salvarTriagemPrioridade']();

      expect(definirSpy).toHaveBeenCalledWith('chm-127', {
        severidade: 2,
        urgencia: 2,
        impacto_operacional: 2,
        prioridade_final: 'MEDIA',
        justificativa_prioridade: null,
      });
      expect(toastSpy).toHaveBeenCalledWith('Triagem e prioridade salvas com sucesso!');
    });
  });

  describe('Mesclagem de Chamados Duplicados (HU03)', () => {
    const filaElegiveis: FilaChamados = {
      itens: [
        {
          id: 'chm-127',
          codigo: 'LUM-2026-000127',
          titulo: 'Chamado atual (deve ser filtrado)',
          unidade: { id: 'u-1', nome: 'U.03 Boa Viagem' },
          categoria: null,
          canal_origem: 'LIGACAO',
          status: 'EM_ATENDIMENTO',
          prioridade: 'ALTA',
          responsavel: { id: 'r-1', nome: 'Ana Souza' },
          aberto_em: '2026-10-07T10:00:00Z',
          atualizado_em: '2026-10-07T10:05:00Z',
        },
        {
          id: 'chm-100',
          codigo: 'LUM-2026-000100',
          titulo: 'Link de internet indisponível na unidade',
          unidade: { id: 'u-1', nome: 'U.03 Boa Viagem' },
          categoria: null,
          canal_origem: 'WHATSAPP',
          status: 'EM_ATENDIMENTO',
          prioridade: 'ALTA',
          responsavel: { id: 'r-2', nome: 'Carlos Lima' },
          aberto_em: '2026-10-07T09:50:00Z',
          atualizado_em: '2026-10-07T10:00:00Z',
        },
        {
          id: 'chm-999',
          codigo: 'LUM-2026-000999',
          titulo: 'Chamado já fechado (deve ser filtrado)',
          unidade: { id: 'u-1', nome: 'U.03 Boa Viagem' },
          categoria: null,
          canal_origem: 'EMAIL',
          status: 'FECHADO',
          prioridade: 'BAIXA',
          responsavel: null,
          aberto_em: '2026-10-06T09:00:00Z',
          atualizado_em: '2026-10-06T12:00:00Z',
        },
      ] as ChamadoResumo[],
      pagina: 0,
      tamanho: 15,
      total_itens: 3,
      total_paginas: 1,
      totais_por_status: {
        ABERTO: 0,
        EM_TRIAGEM: 0,
        EM_ATENDIMENTO: 2,
        AGUARDANDO: 0,
        RESOLVIDO: 0,
        REABERTO: 0,
        FECHADO: 1,
        CANCELADO: 0,
        MESCLADO: 0,
      },
    };

    it('deve mapear chamado_principal, chamados_mesclados, chamado_original e eventos da HU03', () => {
      const apiPrincipal: ChamadoDetalheApiResponse = {
        id: 'chm-100',
        codigo: 'LUM-2026-000100',
        status: 'EM_ATENDIMENTO',
        motivo_espera: null,
        descricao: 'Queda de link na unidade Boa Viagem.',
        canal_origem: 'LIGACAO',
        unidade: { id: 'u-1', nome: 'U.03 Boa Viagem' },
        categoria: null,
        solicitante: { nome: 'Recepção', contato: '+5581999990000' },
        responsavel: { id: 'r-1', nome: 'Ana Souza' },
        prioridade: 'ALTA',
        aberto_em: '2026-11-15T12:00:00Z',
        chamado_principal: null,
        chamados_mesclados: [{ id: 'chm-101', codigo: 'LUM-2026-000101' }],
        registros_contato: [
          {
            id: 'cnt-101',
            canal: 'WHATSAPP',
            direcao: 'RECEBIDO',
            conteudo: 'Relato importado do duplicado.',
            ocorrido_em: '2026-11-15T12:05:00Z',
            solicitante: { nome: 'Coleta', contato: '+5581988881111' },
            registrado_por: 'Ana Souza',
            chamado_original: { id: 'chm-101', codigo: 'LUM-2026-000101' },
          },
        ],
        historico: [
          {
            id_evento: 'ev-vinc',
            tipo: 'RELATO_VINCULADO',
            data: '2026-11-15T12:10:00Z',
            autor: 'Ana Souza',
            detalhes: {
              registro_contato_id: 'cnt-101',
              chamado_mesclado_codigo: 'LUM-2026-000101',
            },
          },
        ],
      };

      const detalhe = mapearChamadoDetalhe(apiPrincipal);
      expect(detalhe.chamado_principal).toBeNull();
      expect(detalhe.chamados_mesclados).toEqual([{ id: 'chm-101', codigo: 'LUM-2026-000101' }]);
      expect(detalhe.registrosContato![0].chamadoOriginal).toEqual({
        id: 'chm-101',
        codigo: 'LUM-2026-000101',
      });
      expect(detalhe.historico[0].titulo).toBe(
        'Relato vinculado do chamado LUM-2026-000101 (WhatsApp)',
      );
      expect(detalhe.historico[0].descricao).toContain('Relato importado do duplicado.');
    });

    it('deve enviar POST /chamados/{id}/mesclar ao chamar chamadoService.mesclar', () => {
      chamadoService.mesclar('chm-127', 'chm-100').subscribe();

      const req = httpMock.expectOne(
        (r) => r.url.endsWith('/chamados/chm-127/mesclar') && r.method === 'POST',
      );
      expect(req.request.body).toEqual({ chamado_principal_id: 'chm-100' });
      req.flush({
        status_code: 200,
        message: 'Chamado mesclado com sucesso',
        data: {
          ...mockDetalhe,
          status: 'MESCLADO',
          chamado_principal: { id: 'chm-100', codigo: 'LUM-2026-000100' },
        },
        errors: null,
      });
    });

    it('deve filtrar chamados elegiveis no modal e confirmar a mesclagem com sucesso', () => {
      vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of(mockDetalhe));
      vi.spyOn(chamadoService, 'listar').mockReturnValue(of(filaElegiveis));
      const mesclarSpy = vi.spyOn(chamadoService, 'mesclar').mockReturnValue(
        of({
          ...mockDetalhe,
          status: 'MESCLADO',
          chamado_principal: { id: 'chm-100', codigo: 'LUM-2026-000100' },
          registrosContato: [],
        }),
      );
      const toastSpy = vi.spyOn(toastService, 'sucesso');

      fixture = TestBed.createComponent(DetalheChamado);
      component = fixture.componentInstance;
      fixture.detectChanges();

      component['abrirModalMesclagem']();
      fixture.detectChanges();

      expect(component['modalMesclagemAberto']()).toBe(true);
      expect(component['candidatosMesclagem']().map((c) => c.id)).toEqual(['chm-100']);

      component['selecionarPrincipalParaMesclagem'](filaElegiveis.itens[1]);
      component['confirmarMesclagem']();
      fixture.detectChanges();

      expect(mesclarSpy).toHaveBeenCalledWith('chm-127', 'chm-100');
      expect(component['modalMesclagemAberto']()).toBe(false);
      expect(toastSpy).toHaveBeenCalledWith(
        'Chamado mesclado ao principal LUM-2026-000100 com sucesso!',
      );
      const el = fixture.nativeElement as HTMLElement;
      expect(el.querySelector('#banner-chamado-mesclado')?.textContent).toContain('LUM-2026-000100');
      expect(el.querySelector('#btn-mesclar-chamado')).toBeNull();
    });

    it('deve exibir card de chamados mesclados e origem do contato no chamado principal', () => {
      const principalDetalhe: ChamadoDetalhe = {
        ...mockDetalhe,
        chamados_mesclados: [{ id: 'chm-101', codigo: 'LUM-2026-000101' }],
        registrosContato: [
          {
            id: 'cnt-1',
            canal: 'WHATSAPP',
            direcao: 'RECEBIDO',
            conteudo: 'Relato importado.',
            dataHoraLocal: '15/11/2026 12:05',
            solicitanteNome: 'Coleta',
            solicitanteContato: '+55 81 9****-1111',
            chamadoOriginal: { id: 'chm-101', codigo: 'LUM-2026-000101' },
          },
        ],
      };
      vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of(principalDetalhe));

      fixture = TestBed.createComponent(DetalheChamado);
      component = fixture.componentInstance;
      fixture.detectChanges();

      const el = fixture.nativeElement as HTMLElement;
      expect(el.querySelector('#card-chamados-mesclados')?.textContent).toContain('LUM-2026-000101');
      expect(el.textContent).toContain('Origem: LUM-2026-000101');
    });
  });

  describe('Encerramento com verificação de rastreabilidade (HU15)', () => {
    const resolvido: ChamadoDetalhe = {
      ...mockDetalhe,
      status: 'RESOLVIDO',
      resolucao: 'Cabo trocado e impressora testada com etiqueta de amostra.',
      causa_raiz: null,
    };

    function itens(pendentes: Partial<Record<CodigoItemVerificacao, string>> = {}): VerificacaoEncerramento {
      const base: Array<[CodigoItemVerificacao, string]> = [
        ['PROBLEMA_E_CATEGORIA', 'Problema e categoria descritos'],
        ['UNIDADE', 'Unidade associada'],
        ['RESPONSAVEL', 'Responsável identificado'],
        ['CONTATO', 'Ao menos um contato registrado'],
        ['CAUSA_RAIZ_OU_JUSTIFICATIVA', 'Causa raiz ou justificativa preenchida'],
        ['RESOLUCAO', 'Resolução detalhada'],
      ];
      const lista = base.map(([codigo, descricao]) => ({
        codigo,
        descricao,
        ok: !pendentes[codigo],
        pendencia: pendentes[codigo] ?? null,
      }));
      const conformes = lista.filter((i) => i.ok).length;
      return { aprovado: conformes === 6, itens_conformes: conformes, total_itens: 6, itens: lista };
    }

    function abrir(verificacao: VerificacaoEncerramento): HTMLElement {
      vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of(resolvido));
      vi.spyOn(chamadoService, 'verificarEncerramento').mockReturnValue(of(verificacao));
      fixture = TestBed.createComponent(DetalheChamado);
      component = fixture.componentInstance;
      fixture.detectChanges();
      const elemento = fixture.nativeElement as HTMLElement;
      (elemento.querySelector('#btn-encerrar-chamado') as HTMLButtonElement).click();
      fixture.detectChanges();
      return elemento;
    }

    const botaoConfirmar = (el: HTMLElement) =>
      el.querySelector('#btn-confirmar-encerramento') as HTMLButtonElement;

    it('mostra o botão de encerrar só para chamado resolvido', () => {
      vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of(mockDetalhe));
      const emAtendimento = TestBed.createComponent(DetalheChamado);
      emAtendimento.detectChanges();
      expect((emAtendimento.nativeElement as HTMLElement).querySelector('#btn-encerrar-chamado')).toBeNull();

      const elemento = abrir(itens());
      expect(chamadoService.verificarEncerramento).toHaveBeenCalledWith('chm-127');
      expect(elemento.querySelector('#modal-encerramento-titulo')?.textContent).toContain('Encerrar chamado');
    });

    it('mostra os seis itens e libera o encerramento quando todos estão conformes', () => {
      const elemento = abrir(itens());

      const linhas = elemento.querySelectorAll('#checklist-encerramento li');
      expect(linhas).toHaveLength(6);
      expect(Array.from(linhas).every((li) => li.getAttribute('data-ok') === 'true')).toBe(true);
      expect(elemento.querySelector('#resumo-verificacao')?.textContent).toContain('pode ser encerrado');
      expect(elemento.querySelector('#campo-justificativa-sem-causa-raiz')).toBeNull();
      expect(botaoConfirmar(elemento).disabled).toBe(false);
    });

    it('aponta as pendências e bloqueia o encerramento', () => {
      const elemento = abrir(itens({ RESPONSAVEL: 'Atribua um responsável ao chamado.' }));

      const responsavel = elemento.querySelector('[data-item="RESPONSAVEL"]');
      expect(responsavel?.getAttribute('data-ok')).toBe('false');
      expect(responsavel?.textContent).toContain('Atribua um responsável ao chamado.');
      expect(elemento.querySelector('#resumo-verificacao')?.textContent).toContain('Resolva as pendências');
      expect(botaoConfirmar(elemento).disabled).toBe(true);
    });

    it('sem causa raiz, libera com justificativa de 15 caracteres e a envia no encerramento', () => {
      const elemento = abrir(
        itens({ CAUSA_RAIZ_OU_JUSTIFICATIVA: 'Informe a causa raiz na resolução ou justifique.' }),
      );
      const fecharSpy = vi
        .spyOn(chamadoService, 'fechar')
        .mockReturnValue(of({ ...resolvido, status: 'FECHADO' }));
      const campo = elemento.querySelector('#campo-justificativa-sem-causa-raiz') as HTMLTextAreaElement;
      expect(campo).not.toBeNull();

      campo.value = 'Sem causa';
      campo.dispatchEvent(new Event('input'));
      fixture.detectChanges();
      expect(botaoConfirmar(elemento).disabled).toBe(true);

      campo.value = 'Falha intermitente, sem causa identificada.';
      campo.dispatchEvent(new Event('input'));
      fixture.detectChanges();
      expect(
        elemento.querySelector('[data-item="CAUSA_RAIZ_OU_JUSTIFICATIVA"]')?.getAttribute('data-ok'),
      ).toBe('true');
      expect(botaoConfirmar(elemento).disabled).toBe(false);

      botaoConfirmar(elemento).click();
      fixture.detectChanges();

      expect(fecharSpy).toHaveBeenCalledWith('chm-127', {
        justificativa_sem_causa_raiz: 'Falha intermitente, sem causa identificada.',
      });
    });

    it('encerra, avisa e atualiza o chamado para fechado', () => {
      const elemento = abrir(itens());
      const fecharSpy = vi
        .spyOn(chamadoService, 'fechar')
        .mockReturnValue(of({ ...resolvido, status: 'FECHADO' }));
      const toastSpy = vi.spyOn(toastService, 'sucesso');

      botaoConfirmar(elemento).click();
      fixture.detectChanges();

      expect(fecharSpy).toHaveBeenCalledWith('chm-127', {});
      expect(toastSpy).toHaveBeenCalledWith('Chamado encerrado.');
      expect(component['chamado']()?.status).toBe('FECHADO');
      expect(component['modalEncerramentoAberto']()).toBe(false);
      expect(elemento.querySelector('#btn-encerrar-chamado')).toBeNull();
    });

    it('mostra as pendências que o servidor devolver e mantém o modal aberto', () => {
      const elemento = abrir(itens());
      vi.spyOn(chamadoService, 'fechar').mockReturnValue(
        throwError(
          () =>
            new HttpErrorResponse({
              status: 422,
              error: {
                message: 'Operação não permitida',
                errors: ['Registre ao menos um contato do solicitante.'],
              },
            }),
        ),
      );

      botaoConfirmar(elemento).click();
      fixture.detectChanges();

      expect(elemento.querySelector('#erros-encerramento')?.textContent).toContain(
        'Registre ao menos um contato do solicitante.',
      );
      expect(component['modalEncerramentoAberto']()).toBe(true);
    });

    it('chama GET /verificacao-encerramento e POST /fechar no backend', () => {
      chamadoService.verificarEncerramento('chm-127').subscribe();
      httpMock
        .expectOne((r) => r.url.endsWith('/chamados/chm-127/verificacao-encerramento') && r.method === 'GET')
        .flush({ status_code: 200, message: 'ok', data: itens(), errors: null });

      chamadoService
        .fechar('chm-127', { justificativa_sem_causa_raiz: 'Falha intermitente sem causa.' })
        .subscribe();
      const req = httpMock.expectOne((r) => r.url.endsWith('/chamados/chm-127/fechar') && r.method === 'POST');
      expect(req.request.body).toEqual({ justificativa_sem_causa_raiz: 'Falha intermitente sem causa.' });
      req.flush({ status_code: 200, message: 'ok', data: { ...resolvido, status: 'FECHADO' }, errors: null });
    });
  });

  describe('Auditoria do contador de SLA no detalhe', () => {
    it('congela o contador em RESOLVIDO e CANCELADO e mantem estourados ativos crescendo', () => {
      const baseAbertura = '2026-11-19T10:00:00Z';
      const resolucaoIso = '2026-11-19T10:25:00Z';
      const cancelamentoIso = '2026-11-19T10:40:00Z';

      // 1) Resolvido congela em 25 min mesmo com o relógio avançando 12h
      component['slaService'].agora.set(new Date('2026-11-19T22:00:00Z').getTime());
      component['chamado'].set({
        ...mockDetalhe,
        status: 'RESOLVIDO',
        aberto_em_iso: baseAbertura,
        resolvido_em_iso: resolucaoIso,
      });
      const slaResolvido1 = component['slaItensDinamicos']();
      component['slaService'].agora.set(new Date('2026-11-20T10:00:00Z').getTime());
      const slaResolvido2 = component['slaItensDinamicos']();
      expect(slaResolvido1[2].situacaoTexto).toBe('Cumprida em 25 min');
      expect(slaResolvido2[2].situacaoTexto).toBe('Cumprida em 25 min');

      // 2) Cancelado congela no timestamp do evento CHAMADO_CANCELADO e não estoura
      component['chamado'].set({
        ...mockDetalhe,
        status: 'CANCELADO',
        prioridade: null,
        primeira_resposta_em: null,
        aberto_em_iso: baseAbertura,
        historico: [
          {
            id: 'ev-canc',
            tipo: 'CHAMADO_CANCELADO',
            titulo: 'Chamado cancelado',
            hora: '10:40',
            dataCompleta: '19/11/2026 10:40',
            ocorridoEmIso: cancelamentoIso,
          },
        ],
      });
      const slaCancelado = component['slaItensDinamicos']();
      expect(slaCancelado[0].situacaoTexto).toBe('Encerrada (cancelado)');
      expect(slaCancelado[2].situacaoTexto).toBe('Cancelado após 40 min');

      // 3) Chamado ativo estourado continua aumentando conforme o relógio avança
      component['chamado'].set({
        ...mockDetalhe,
        status: 'EM_ATENDIMENTO',
        prioridade: 'ALTA',
        aberto_em_iso: baseAbertura,
        resolvido_em_iso: null,
      });
      component['slaService'].agora.set(new Date('2026-11-19T14:00:00Z').getTime()); // +2h de excesso
      const estouradoAntes = component['slaItensDinamicos']()[2].situacaoTexto;
      component['slaService'].agora.set(new Date('2026-11-19T16:00:00Z').getTime()); // +4h de excesso
      const estouradoDepois = component['slaItensDinamicos']()[2].situacaoTexto;
      expect(estouradoAntes).toBe('Estourado · +2 h');
      expect(estouradoDepois).toBe('Estourado · +4 h');
    });

    it('deve marcar Primeira resposta como cumprida ou estourada conforme o tempo real até primeira_resposta_em_iso', () => {
      const baseAbertura = '2026-11-19T10:00:00Z';

      component['chamado'].set({
        ...mockDetalhe,
        status: 'EM_ATENDIMENTO',
        aberto_em_iso: baseAbertura,
        primeira_resposta_em: '10:12',
        primeira_resposta_em_iso: '2026-11-19T10:12:00Z',
      });
      const slaNoPrazo = component['slaItensDinamicos']()[1];
      expect(slaNoPrazo.situacaoTexto).toBe('Cumprida em 12 min');
      expect(slaNoPrazo.estiloBarra).toBe('bg-[#22c55e]');

      component['chamado'].set({
        ...mockDetalhe,
        status: 'EM_ATENDIMENTO',
        aberto_em_iso: baseAbertura,
        primeira_resposta_em: '11:30',
        primeira_resposta_em_iso: '2026-11-19T11:30:00Z',
      });
      const slaEstourado = component['slaItensDinamicos']()[1];
      expect(slaEstourado.situacaoTexto).toBe('Estourada · respondido em 1 h 30 min');
      expect(slaEstourado.estiloBarra).toBe('bg-[#dc2626]');
    });
  });

  describe('Governança na atribuição, justificativa e conflito 409 (HU19)', () => {
    it('deve abrir modal de justificativa ao assumir chamado que já possui outro responsável', () => {
      const authService = TestBed.inject(AuthService);
      vi.spyOn(authService, 'usuario').mockReturnValue({
        id: 'u-1',
        nome: 'Analista Um',
        email: 'analista1@lumen.local',
        perfil: 'ANALISTA_SUPORTE',
      });
      const chamadoComDono = {
        ...mockDetalhe,
        responsavel: { id: 'outro-analista', nome: 'Mariana Souza' },
        versao: 2,
      };
      vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of(chamadoComDono));
      const atribuirSpy = vi.spyOn(chamadoService, 'atribuirResponsavel').mockReturnValue(
        of({ ...chamadoComDono, responsavel: { id: 'u-1', nome: 'Analista Um' }, versao: 3 }),
      );

      fixture = TestBed.createComponent(DetalheChamado);
      component = fixture.componentInstance;
      fixture.detectChanges();

      component['assumirChamado']();
      expect(component['modalReatribuicaoAberto']()).toBe(true);
      expect(atribuirSpy).not.toHaveBeenCalled();

      component['justificativaReatribuicao'].set('Curto demais');
      expect(component['justificativaReatribuicaoValida']()).toBe(false);

      component['justificativaReatribuicao'].set('Analista anterior em férias, assumindo atendimento.');
      expect(component['justificativaReatribuicaoValida']()).toBe(true);

      component['confirmarReatribuicao']();
      expect(atribuirSpy).toHaveBeenCalledWith(
        'chm-127',
        'u-1',
        'Analista anterior em férias, assumindo atendimento.',
        2,
      );
      expect(component['modalReatribuicaoAberto']()).toBe(false);
    });

    it('deve exibir toast e recarregar o chamado ao receber 409 Conflict', () => {
      const authService = TestBed.inject(AuthService);
      vi.spyOn(authService, 'usuario').mockReturnValue({
        id: 'u-1',
        nome: 'Analista Um',
        email: 'analista1@lumen.local',
        perfil: 'ANALISTA_SUPORTE',
      });
      const chamadoSemDono = { ...mockDetalhe, responsavel: null, versao: 0 };
      const chamadoAtualizado = {
        ...mockDetalhe,
        responsavel: { id: 'u-2', nome: 'Outro Analista' },
        versao: 1,
      };
      const buscarSpy = vi
        .spyOn(chamadoService, 'buscarPorId')
        .mockReturnValueOnce(of(chamadoSemDono))
        .mockReturnValueOnce(of(chamadoAtualizado));
      const toastSpy = vi.spyOn(toastService, 'erro');
      vi.spyOn(chamadoService, 'atribuirResponsavel').mockReturnValue(
        throwError(
          () =>
            new HttpErrorResponse({
              status: 409,
              error: { message: 'Conflito', errors: ['Este chamado já foi assumido por Outro Analista.'] },
            }),
        ),
      );

      fixture = TestBed.createComponent(DetalheChamado);
      component = fixture.componentInstance;
      fixture.detectChanges();

      component['assumirChamado']();

      expect(toastSpy).toHaveBeenCalledWith('Este chamado já foi assumido por Outro Analista.');
      expect(buscarSpy).toHaveBeenCalledTimes(2);
      expect(component['chamado']()?.responsavel?.nome).toBe('Outro Analista');
    });
  });

  describe('Visão e Reatribuição pelo Gestor de Unidade (HU20 / RN04 / RN06)', () => {
    it('deve exibir botão de reatribuição, ocultar Matriz 3D/ações técnicas e bloquear anexos para GESTOR_UNIDADE', () => {
      const authService = TestBed.inject(AuthService);
      vi.spyOn(authService, 'usuario').mockReturnValue({
        id: 'u-gestor',
        nome: 'Gestor Boa Viagem',
        email: 'gestor.bvg@lumen.local',
        perfil: 'GESTOR_UNIDADE',
        unidades: [{ id: 'u-1', nome: 'U.03 Boa Viagem' }],
      });
      vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of(mockDetalhe));
      vi.spyOn(chamadoService, 'listarAnexos').mockReturnValue(
        of([
          {
            id: 'anx-1',
            chamado_id: mockDetalhe.id,
            nome_original: 'print-erro.png',
            mime_type: 'image/png',
            tamanho_bytes: 2048,
            hash_sha256: 'a'.repeat(64),
            enviado_por_id: 'a-1',
            enviado_por_nome: 'Analista Um',
            criado_em: '2026-11-26T13:00:00Z',
          },
        ]),
      );

      fixture = TestBed.createComponent(DetalheChamado);
      component = fixture.componentInstance;
      fixture.detectChanges();

      const el = fixture.nativeElement as HTMLElement;
      expect(el.querySelector('#btn-reatribuir-analista')).not.toBeNull();
      expect(el.querySelector('#btn-avaliar-prioridade')).toBeNull();
      expect(el.querySelector('#btn-alterar-status')).toBeNull();
      expect(component['podeVisualizarAnexos']()).toBe(false);
    });

    it('deve carregar analistas ativos e exigir justificativa ao reatribuir chamado com responsável', () => {
      const authService = TestBed.inject(AuthService);
      const analistaService = TestBed.inject(AnalistaService);
      vi.spyOn(authService, 'usuario').mockReturnValue({
        id: 'u-gestor',
        nome: 'Gestor Boa Viagem',
        email: 'gestor.bvg@lumen.local',
        perfil: 'GESTOR_UNIDADE',
        unidades: [{ id: 'u-1', nome: 'U.03 Boa Viagem' }],
      });
      const chamadoComDono = {
        ...mockDetalhe,
        responsavel: { id: 'a-1', nome: 'Analista Um' },
        versao: 3,
      };
      vi.spyOn(chamadoService, 'buscarPorId').mockReturnValue(of(chamadoComDono));
      vi.spyOn(analistaService, 'listar').mockReturnValue(
        of([
          { id: 'a-1', nome: 'Analista Um', email: 'a1@lumen.local', perfil: 'ANALISTA_SUPORTE', ativo: true, criado_em: '' },
          { id: 'a-2', nome: 'Analista Dois', email: 'a2@lumen.local', perfil: 'ANALISTA_SUPORTE', ativo: true, criado_em: '' },
        ]),
      );
      const atribuirSpy = vi
        .spyOn(chamadoService, 'atribuirResponsavel')
        .mockReturnValue(of({ ...chamadoComDono, responsavel: { id: 'a-2', nome: 'Analista Dois' } }));

      fixture = TestBed.createComponent(DetalheChamado);
      component = fixture.componentInstance;
      fixture.detectChanges();

      component['abrirModalReatribuicaoGestor']();
      expect(component['modalReatribuicaoAberto']()).toBe(true);
      expect(component['analistaDestinoId']()).toBe('a-2');
      expect(component['podeConfirmarReatribuicao']()).toBe(false);

      component['justificativaReatribuicao'].set('Analista anterior em atendimento crítico presencial na unidade.');
      expect(component['podeConfirmarReatribuicao']()).toBe(true);

      component['confirmarReatribuicao']();
      expect(atribuirSpy).toHaveBeenCalledWith(
        chamadoComDono.id,
        'a-2',
        'Analista anterior em atendimento crítico presencial na unidade.',
        3,
      );
    });
  });
});
