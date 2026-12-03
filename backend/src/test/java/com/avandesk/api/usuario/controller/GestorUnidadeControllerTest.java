package com.avandesk.api.usuario.controller;

import com.avandesk.api.core.config.SecurityConfig;
import com.avandesk.api.core.exception.GlobalExceptionHandler;
import com.avandesk.api.unidade.dto.UnidadeResumoResponse;
import com.avandesk.api.usuario.dto.GestorUnidadeCadastradoResponse;
import com.avandesk.api.usuario.dto.GestorUnidadeResponse;
import com.avandesk.api.usuario.repository.UsuarioRepository;
import com.avandesk.api.usuario.service.GestorUnidadeService;
import com.avandesk.api.usuario.service.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(GestorUnidadeController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class GestorUnidadeControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private GestorUnidadeService gestorUnidadeService;
    @MockitoBean private UsuarioRepository usuarioRepository;
    @MockitoBean private JwtService jwtService;

    @Test
    @WithMockUser(username = "analista1@lumen.local", roles = "ANALISTA_SUPORTE")
    void deveBloquearAnalistaCom403() throws Exception {
        mockMvc.perform(get("/api/v1/gestores-unidade"))
            .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "lideranca@lumen.local", roles = "LIDERANCA_TI")
    void liderancaListaECadastraGestorDeUnidade() throws Exception {
        UUID unidadeId = UUID.randomUUID();
        GestorUnidadeResponse gestor = new GestorUnidadeResponse(
            UUID.randomUUID(), "Carla Menezes", "carla@lumen.local", true,
            new UnidadeResumoResponse(unidadeId, "U.03 Boa Viagem"), Instant.now());

        when(gestorUnidadeService.listar(null)).thenReturn(List.of(gestor));
        when(gestorUnidadeService.cadastrar(any())).thenReturn(new GestorUnidadeCadastradoResponse(gestor, "Temp#1234"));

        mockMvc.perform(get("/api/v1/gestores-unidade"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].nome").value("Carla Menezes"));

        mockMvc.perform(post("/api/v1/gestores-unidade")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"nome": "Carla Menezes", "email": "carla@lumen.local", "unidade_id": "%s"}
                    """.formatted(unidadeId)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.senha_temporaria").value("Temp#1234"));
    }
}
