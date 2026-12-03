package com.avandesk.api.chamado.controller;

import com.avandesk.api.chamado.service.AnexoService;
import com.avandesk.api.chamado.service.ChamadoService;
import com.avandesk.api.chamado.service.FilaChamadosService;
import com.avandesk.api.core.config.SecurityConfig;
import com.avandesk.api.dashboard.controller.DashboardController;
import com.avandesk.api.dashboard.service.DashboardPainelService;
import com.avandesk.api.dashboard.service.DashboardService;
import com.avandesk.api.usuario.repository.UsuarioRepository;
import com.avandesk.api.usuario.service.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Testes Web/Security de fronteira RBAC para GESTOR_UNIDADE (HU20 / T20.4).
 */
@WebMvcTest({ChamadoController.class, AnexoController.class, DashboardController.class})
@Import(SecurityConfig.class)
class GestorUnidadeControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private ChamadoService chamadoService;
    @MockitoBean private FilaChamadosService filaChamadosService;
    @MockitoBean private AnexoService anexoService;
    @MockitoBean private DashboardService dashboardService;
    @MockitoBean private DashboardPainelService dashboardPainelService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private UsuarioRepository usuarioRepository;

    @Test
    @WithMockUser(roles = "GESTOR_UNIDADE")
    void gestorDeveReceber403AoTentarBaixarAnexoRn06() throws Exception {
        mockMvc.perform(get("/api/v1/anexos/{id}/conteudo", UUID.randomUUID()))
            .andExpect(status().isForbidden());

        verifyNoInteractions(anexoService);
    }

    @Test
    @WithMockUser(roles = "GESTOR_UNIDADE")
    void gestorDeveReceber403AoTentarDefinirPrioridadeRn04() throws Exception {
        mockMvc.perform(patch("/api/v1/chamados/{id}/prioridade", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"severidade": 3, "urgencia": 3, "impacto_operacional": 3}
                    """))
            .andExpect(status().isForbidden());

        verifyNoInteractions(chamadoService);
    }

    @Test
    @WithMockUser(roles = "GESTOR_UNIDADE")
    void gestorDeveReceber403AoTentarAlterarStatusTecnico() throws Exception {
        mockMvc.perform(patch("/api/v1/chamados/{id}/status", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"status": "EM_TRIAGEM"}
                    """))
            .andExpect(status().isForbidden());

        verifyNoInteractions(chamadoService);
    }
}
