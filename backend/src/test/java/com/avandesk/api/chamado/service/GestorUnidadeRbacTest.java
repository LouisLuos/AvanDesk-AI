package com.avandesk.api.chamado.service;

import com.avandesk.api.catalogo.service.CategoriaService;
import com.avandesk.api.catalogo.service.SistemaEquipamentoService;
import com.avandesk.api.chamado.dto.FiltroChamados;
import com.avandesk.api.chamado.dto.PrioridadeRequest;
import com.avandesk.api.chamado.entity.Anexo;
import com.avandesk.api.chamado.entity.CanalOrigem;
import com.avandesk.api.chamado.entity.Chamado;
import com.avandesk.api.chamado.entity.OrigemDado;
import com.avandesk.api.chamado.entity.Prioridade;
import com.avandesk.api.chamado.entity.Solicitante;
import com.avandesk.api.chamado.entity.StatusChamado;
import com.avandesk.api.chamado.port.AnexoStoragePort;
import com.avandesk.api.chamado.repository.AnexoRepository;
import com.avandesk.api.chamado.repository.ChamadoRepository;
import com.avandesk.api.chamado.repository.EscalonamentoRepository;
import com.avandesk.api.chamado.repository.EventoHistoricoRepository;
import com.avandesk.api.chamado.repository.RegistroContatoRepository;
import com.avandesk.api.core.config.NexoProperties;
import com.avandesk.api.dashboard.repository.DashboardRepository;
import com.avandesk.api.dashboard.service.DashboardService;
import com.avandesk.api.sla.domain.SlaDomainService;
import com.avandesk.api.unidade.entity.Unidade;
import com.avandesk.api.unidade.service.UnidadeService;
import com.avandesk.api.usuario.entity.PerfilUsuario;
import com.avandesk.api.usuario.entity.Usuario;
import com.avandesk.api.usuario.service.UsuarioLogadoService;
import com.avandesk.api.usuario.service.UsuarioService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Testes de fronteira RBAC/IDOR para GESTOR_UNIDADE (HU20 / acesso somente leitura):
 * isolamento entre unidades na fila/detalhe/anexos, bloqueio de mutações (RN04/atribuição)
 * e bloqueio de anexos sensíveis (RN06).
 */
@ExtendWith(MockitoExtension.class)
class GestorUnidadeRbacTest {

    @Mock private ChamadoRepository chamadoRepository;
    @Mock private RegistroContatoRepository registroContatoRepository;
    @Mock private EscalonamentoRepository escalonamentoRepository;
    @Mock private EventoHistoricoRepository eventoHistoricoRepository;
    @Mock private EventoHistoricoService eventoHistoricoService;
    @Mock private UnidadeService unidadeService;
    @Mock private CategoriaService categoriaService;
    @Mock private SistemaEquipamentoService sistemaEquipamentoService;
    @Mock private SolicitanteService solicitanteService;
    @Mock private UsuarioLogadoService usuarioLogadoService;
    @Mock private UsuarioService usuarioService;
    @Mock private NexoProperties nexoProperties;
    @Mock private SlaDomainService slaDomainService;
    @Mock private AnexoRepository anexoRepository;
    @Mock private AnexoStoragePort anexoStoragePort;
    @Mock private DashboardRepository dashboardRepository;

    private ChamadoService chamadoService;
    private FilaChamadosService filaChamadosService;
    private AnexoService anexoService;
    private DashboardService dashboardService;

    private Unidade unidadeA;
    private Unidade unidadeB;
    private Usuario gestorUnidadeA;
    private Usuario analistaUm;
    private Usuario analistaDois;

    @BeforeEach
    void configurar() {
        chamadoService = new ChamadoService(
            chamadoRepository, registroContatoRepository, escalonamentoRepository,
            eventoHistoricoService, unidadeService, categoriaService,
            sistemaEquipamentoService, solicitanteService, usuarioLogadoService,
            usuarioService, nexoProperties, slaDomainService
        );
        filaChamadosService = new FilaChamadosService(
            chamadoRepository, eventoHistoricoRepository, usuarioLogadoService
        );
        anexoService = new AnexoService(
            anexoRepository, chamadoRepository, anexoStoragePort,
            eventoHistoricoService, usuarioLogadoService
        );
        dashboardService = new DashboardService(
            dashboardRepository, nexoProperties, usuarioLogadoService
        );

        unidadeA = criarUnidade("U.03 Boa Viagem", "LUM-BVG");
        unidadeB = criarUnidade("U.07 Recife Centro", "LUM-RCT");

        gestorUnidadeA = new Usuario();
        gestorUnidadeA.setId(UUID.randomUUID());
        gestorUnidadeA.setNome("Gestor Boa Viagem");
        gestorUnidadeA.setEmail("gestor.bvg@lumen.local");
        gestorUnidadeA.setPerfil(PerfilUsuario.GESTOR_UNIDADE);
        gestorUnidadeA.setUnidade(unidadeA);

        analistaUm = criarAnalista("Analista Um", "analista1@lumen.local");
        analistaDois = criarAnalista("Analista Dois", "analista2@lumen.local");
    }

    @AfterEach
    void limparContexto() {
        SecurityContextHolder.clearContext();
    }

    private void autenticarGestor() {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(
                gestorUnidadeA.getEmail(),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_GESTOR_UNIDADE"))
            )
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void gestorDaUnidadeAListaFilaRestritaASuaPropriaUnidade() {
        autenticarGestor();
        when(usuarioLogadoService.obterUsuarioLogado()).thenReturn(gestorUnidadeA);
        when(chamadoRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());
        when(chamadoRepository.contarPorStatus(any(Specification.class))).thenReturn(Map.of());
        when(chamadoRepository.contarEstourados(any(Specification.class))).thenReturn(0L);

        FiltroChamados filtroSemUnidade = new FiltroChamados(
            null, null, null, null, null, false, false, null);

        var resposta = filaChamadosService.listar(filtroSemUnidade, false, 0, 20);
        assertThat(resposta.itens()).isEmpty();

        ArgumentCaptor<Specification<Chamado>> specCaptor = ArgumentCaptor.forClass(Specification.class);
        verify(chamadoRepository).findAll(specCaptor.capture(), any(Pageable.class));
        assertThat(specCaptor.getValue()).isNotNull();
    }

    @Test
    void gestorDaUnidadeANaoDeveFiltrarFilaDaUnidadeB() {
        autenticarGestor();
        when(usuarioLogadoService.obterUsuarioLogado()).thenReturn(gestorUnidadeA);
        FiltroChamados filtroUnidadeB = new FiltroChamados(
            null, unidadeB.getId(), null, null, null, false, false, null);

        assertThatThrownBy(() -> filaChamadosService.listar(filtroUnidadeB, false, 0, 20))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("unidade");
        verifyNoInteractions(chamadoRepository);
    }

    @Test
    void gestorDaUnidadeANaoDeveConsultarDetalheDeChamadoDaUnidadeB() {
        Chamado chamadoB = criarChamado(unidadeB, analistaUm);
        when(chamadoRepository.findDetalheById(chamadoB.getId())).thenReturn(Optional.of(chamadoB));
        when(usuarioLogadoService.obterUsuarioLogado()).thenReturn(gestorUnidadeA);

        assertThatThrownBy(() -> chamadoService.detalhar(chamadoB.getId()))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("unidade");
    }

    @Test
    void gestorDaUnidadeAPodeConsultarDetalheDeChamadoDaSuaUnidade() {
        Chamado chamadoA = criarChamado(unidadeA, analistaUm);
        when(chamadoRepository.findDetalheById(chamadoA.getId())).thenReturn(Optional.of(chamadoA));
        when(usuarioLogadoService.obterUsuarioLogado()).thenReturn(gestorUnidadeA);
        when(registroContatoRepository.findByChamadoIdOrderByOcorridoEmAsc(chamadoA.getId())).thenReturn(List.of());
        when(escalonamentoRepository.findByChamadoIdOrderByEnviadoEmAsc(chamadoA.getId())).thenReturn(List.of());
        when(eventoHistoricoService.listarDoChamado(chamadoA.getId())).thenReturn(List.of());
        when(chamadoRepository.listarMesclados(chamadoA.getId())).thenReturn(List.of());

        var detalhe = chamadoService.detalhar(chamadoA.getId());
        assertThat(detalhe.id()).isEqualTo(chamadoA.getId());
        assertThat(detalhe.unidade().id()).isEqualTo(unidadeA.getId());
    }

    @Test
    void gestorNaoDeveAtribuirOuReatribuirChamadoPorSerSomenteLeitura() {
        Chamado chamadoA = criarChamado(unidadeA, analistaUm);
        when(chamadoRepository.findDetalheById(chamadoA.getId())).thenReturn(Optional.of(chamadoA));
        when(usuarioLogadoService.obterUsuarioLogado()).thenReturn(gestorUnidadeA);

        assertThatThrownBy(() -> chamadoService.atribuirResponsavel(
            chamadoA.getId(), analistaDois.getId(), "Justificativa valida com mais de quinze caracteres.", null))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("somente leitura");
        verifyNoInteractions(eventoHistoricoService);
    }

    @Test
    void gestorNaoDeveAlterarPrioridadePelaMatriz3DRn04() {
        Chamado chamadoA = criarChamado(unidadeA, analistaUm);
        when(chamadoRepository.findDetalheById(chamadoA.getId())).thenReturn(Optional.of(chamadoA));
        when(usuarioLogadoService.obterUsuarioLogado()).thenReturn(gestorUnidadeA);

        PrioridadeRequest request = new PrioridadeRequest((short) 3, (short) 3, (short) 3, Prioridade.ALTA, null);

        assertThatThrownBy(() -> chamadoService.definirPrioridade(chamadoA.getId(), request))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("RN04");
    }

    @Test
    void gestorNaoDeveListarMetadadosDeAnexoDeChamadoDaUnidadeB() {
        Chamado chamadoB = criarChamado(unidadeB, analistaUm);
        when(chamadoRepository.findDetalheById(chamadoB.getId())).thenReturn(Optional.of(chamadoB));
        when(usuarioLogadoService.obterUsuarioLogado()).thenReturn(gestorUnidadeA);

        assertThatThrownBy(() -> anexoService.listarDoChamado(chamadoB.getId()))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("unidade");
        verifyNoInteractions(anexoRepository);
    }

    @Test
    void gestorNaoDeveVisualizarConteudoDeAnexoClinicoRn06() {
        Chamado chamadoA = criarChamado(unidadeA, analistaUm);
        Anexo anexo = new Anexo();
        anexo.setId(UUID.randomUUID());
        anexo.setChamado(chamadoA);
        anexo.setNomeOriginal("evidencia.png");
        anexo.setChaveStorage("chamados/evidencia.png");

        when(anexoRepository.findDetalheParaAuditoriaById(anexo.getId())).thenReturn(Optional.of(anexo));
        when(usuarioLogadoService.obterUsuarioLogado()).thenReturn(gestorUnidadeA);

        assertThatThrownBy(() -> anexoService.obterConteudoAuditado(anexo.getId()))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("RN06");
        verifyNoInteractions(anexoStoragePort, eventoHistoricoService);
    }

    @Test
    void gestorDaUnidadeANaoDeveConsultarMetricasDaUnidadeB() {
        autenticarGestor();
        when(usuarioLogadoService.obterUsuarioLogado()).thenReturn(gestorUnidadeA);

        assertThatThrownBy(() -> dashboardService.consultarMetricas(null, null, unidadeB.getId()))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("unidade");
        verifyNoInteractions(dashboardRepository);
    }

    private static Unidade criarUnidade(String nome, String identificacao) {
        Unidade u = new Unidade();
        u.setId(UUID.randomUUID());
        u.setNome(nome);
        u.setIdentificacao(identificacao);
        u.setAtivo(true);
        return u;
    }

    private static Usuario criarAnalista(String nome, String email) {
        Usuario u = new Usuario();
        u.setId(UUID.randomUUID());
        u.setNome(nome);
        u.setEmail(email);
        u.setPerfil(PerfilUsuario.ANALISTA_SUPORTE);
        u.setAtivo(true);
        return u;
    }

    private static Chamado criarChamado(Unidade unidade, Usuario responsavel) {
        Solicitante sol = new Solicitante();
        sol.setId(UUID.randomUUID());
        sol.setNome("Solicitante Teste");
        sol.setEmail("solicitante@lumen.local");

        Chamado c = new Chamado();
        c.setId(UUID.randomUUID());
        c.setCodigo("LUM-2026-000101");
        c.setUnidade(unidade);
        c.setSolicitante(sol);
        c.setCanalOrigem(CanalOrigem.LIGACAO);
        c.setDescricao("Chamado de teste para RBAC de gestor.");
        c.setOrigemDado(OrigemDado.TESTE);
        c.setResponsavel(responsavel);
        c.setStatus(StatusChamado.EM_ATENDIMENTO);
        c.setAbertoEm(Instant.now());
        return c;
    }
}
