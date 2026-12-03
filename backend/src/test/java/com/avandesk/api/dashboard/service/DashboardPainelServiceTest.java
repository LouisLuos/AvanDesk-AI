package com.avandesk.api.dashboard.service;

import com.avandesk.api.chamado.entity.OrigemDado;
import com.avandesk.api.core.exception.RegraNegocioException;
import com.avandesk.api.dashboard.dto.AgrupamentoVolumeBarras;
import com.avandesk.api.dashboard.dto.DashboardResumoResponse;
import com.avandesk.api.dashboard.dto.DistribuicaoPrioridadesResponse;
import com.avandesk.api.dashboard.dto.VolumeBarrasResponse;
import com.avandesk.api.dashboard.repository.DashboardRepository;
import com.avandesk.api.dashboard.repository.DashboardRepository.DistribuicaoPrioridadeRow;
import com.avandesk.api.dashboard.repository.DashboardRepository.ResumoPainelHu23Row;
import com.avandesk.api.dashboard.repository.DashboardRepository.VolumeBarraRow;
import com.avandesk.api.unidade.entity.Unidade;
import com.avandesk.api.usuario.entity.PerfilUsuario;
import com.avandesk.api.usuario.entity.Usuario;
import com.avandesk.api.usuario.service.UsuarioLogadoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardPainelServiceTest {

    @Mock
    private DashboardRepository dashboardRepository;

    @Mock
    private UsuarioLogadoService usuarioLogadoService;

    private DashboardPainelService service;

    @BeforeEach
    void setUp() {
        service = new DashboardPainelService(dashboardRepository, usuarioLogadoService);
    }

    @Test
    void deveImporUnidadeDoGestorQuandoFiltroNaoInformado() {
        UUID unidadeGestorId = UUID.randomUUID();
        when(usuarioLogadoService.obterUsuarioLogado()).thenReturn(criarGestor(unidadeGestorId, "U.03 Boa Viagem"));
        when(dashboardRepository.buscarResumoPainelHu23(
            any(), any(), eq(unidadeGestorId), isNull(), eq(OrigemDado.REAL)
        )).thenReturn(new ResumoPainelHu23Row(5L, 2L, 4L, 3L, 900.0, 3600.0));

        DashboardResumoResponse resumo = service.obterResumo(null, null, null, null);

        assertEquals(unidadeGestorId, resumo.periodo().unidadeIdEfetivo());
        assertEquals("U.03 Boa Viagem", resumo.periodo().unidadeNomeEfetivo());
        assertEquals(5L, resumo.totalEmAberto());
        assertEquals(2L, resumo.totalEstourados());
        assertEquals(75.0, resumo.percentualResolvidoNoPrazo());
        assertEquals(900.0, resumo.tempoMedioPrimeiraRespostaSegundos());
        assertEquals(3600.0, resumo.tempoMedioResolucaoSegundos());
    }

    @Test
    void deveBloquearGestorTentandoConsultarOutraUnidade() {
        UUID unidadeGestorId = UUID.randomUUID();
        UUID outraUnidadeId = UUID.randomUUID();
        when(usuarioLogadoService.obterUsuarioLogado()).thenReturn(criarGestor(unidadeGestorId, "U.03 Boa Viagem"));

        assertThrows(
            AccessDeniedException.class,
            () -> service.obterResumo(null, null, outraUnidadeId, null)
        );
        verifyNoInteractions(dashboardRepository);
    }

    @Test
    void devePermitirLiderancaFiltrarQualquerUnidade() {
        UUID unidadeFiltro = UUID.randomUUID();
        when(usuarioLogadoService.obterUsuarioLogado()).thenReturn(criarUsuario(PerfilUsuario.LIDERANCA_TI));
        when(dashboardRepository.buscarVolumeBarrasHu23(
            any(), any(), eq(unidadeFiltro), isNull(), eq(AgrupamentoVolumeBarras.DIARIO), eq(OrigemDado.REAL)
        )).thenReturn(List.of(
            new VolumeBarraRow("2026-12-01", "01/12", 3L),
            new VolumeBarraRow("2026-12-02", "02/12", 1L)
        ));

        VolumeBarrasResponse barras = service.obterVolumeBarras(
            null, null, unidadeFiltro, null, AgrupamentoVolumeBarras.DIARIO
        );

        assertEquals(4L, barras.totalGeral());
        assertEquals(2, barras.itens().size());
        assertEquals(75.0, barras.itens().get(0).incidenciaPercentual());
        assertEquals(25.0, barras.itens().get(1).incidenciaPercentual());
    }

    @Test
    void deveRetornarQuatroPrioridadesEmOrdemFixaMesmoComBaseVazia() {
        when(usuarioLogadoService.obterUsuarioLogado()).thenReturn(criarUsuario(PerfilUsuario.LIDERANCA_TI));
        when(dashboardRepository.buscarDistribuicaoPrioridadesHu23(
            any(), any(), isNull(), isNull(), eq(OrigemDado.REAL)
        )).thenReturn(List.of());

        DistribuicaoPrioridadesResponse resp = service.obterDistribuicaoPrioridades(null, null, null, null);

        assertEquals(0L, resp.totalGeral());
        assertEquals(4, resp.itens().size());
        assertEquals("P1", resp.itens().get(0).codigo());
        assertEquals("P2", resp.itens().get(1).codigo());
        assertEquals("P3", resp.itens().get(2).codigo());
        assertEquals("SEM_PRIORIDADE", resp.itens().get(3).codigo());
        assertEquals(0.0, resp.itens().get(0).percentual());
    }

    @Test
    void deveRejeitarJanelaComInicioMaiorQueFim() {
        Instant inicio = Instant.parse("2026-12-10T00:00:00Z");
        Instant fim = Instant.parse("2026-12-01T00:00:00Z");

        assertThrows(
            RegraNegocioException.class,
            () -> service.obterResumo(inicio, fim, null, null)
        );
        verifyNoInteractions(dashboardRepository);
    }

    private static Usuario criarUsuario(PerfilUsuario perfil) {
        Usuario u = new Usuario();
        u.setId(UUID.randomUUID());
        u.setNome("Usuario Teste");
        u.setEmail("teste@lumen.local");
        u.setPerfil(perfil);
        return u;
    }

    private static Usuario criarGestor(UUID unidadeId, String unidadeNome) {
        Usuario u = criarUsuario(PerfilUsuario.GESTOR_UNIDADE);
        Unidade unidade = new Unidade();
        unidade.setId(unidadeId);
        unidade.setNome(unidadeNome);
        u.setUnidade(unidade);
        return u;
    }
}
