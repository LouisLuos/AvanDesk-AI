package com.avandesk.api.solicitante.controller;

import com.avandesk.api.chamado.dto.ChamadoResponse;
import com.avandesk.api.chamado.entity.CanalOrigem;
import com.avandesk.api.chamado.entity.DirecaoContato;
import com.avandesk.api.chamado.entity.OrigemDado;
import com.avandesk.api.chamado.entity.StatusChamado;
import com.avandesk.api.core.config.SecurityConfig;
import com.avandesk.api.core.exception.GlobalExceptionHandler;
import com.avandesk.api.core.exception.RecursoNaoEncontradoException;
import com.avandesk.api.solicitante.dto.MensagemPortalResponse;
import com.avandesk.api.solicitante.dto.SolicitanteChamadoDetalheResponse;
import com.avandesk.api.solicitante.dto.SolicitanteListaChamadosResponse;
import com.avandesk.api.solicitante.service.SolicitanteChamadoService;
import com.avandesk.api.unidade.dto.UnidadeResumoResponse;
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

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SolicitanteChamadoController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class SolicitanteChamadoControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SolicitanteChamadoService solicitanteChamadoService;

    @MockitoBean
    private UsuarioRepository usuarioRepository;

    @MockitoBean
    private JwtService jwtService;

    @Test
    @WithMockUser(username = "analista1@lumen.local", roles = "ANALISTA_SUPORTE")
    void deveBloquearAnalistaNaRotaExclusivaDoSolicitanteCom403() throws Exception {
        mockMvc.perform(get("/api/v1/solicitante/chamados"))
            .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "ana.ribeiro@lumen.local", roles = "SOLICITANTE")
    void solicitanteListaEEnviaMensagemComSucessoERecebe404EmIdor() throws Exception {
        UUID chamadoId = UUID.randomUUID();
        UUID outroId = UUID.randomUUID();

        when(solicitanteChamadoService.listarMeusChamados(0, 20))
            .thenReturn(new SolicitanteListaChamadosResponse(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/api/v1/solicitante/chamados"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.itens").isArray());

        when(solicitanteChamadoService.detalharMeuChamado(outroId))
            .thenThrow(new RecursoNaoEncontradoException("Chamado não encontrado."));

        mockMvc.perform(get("/api/v1/solicitante/chamados/{id}", outroId))
            .andExpect(status().isNotFound());

        SolicitanteChamadoDetalheResponse detalhe = new SolicitanteChamadoDetalheResponse(
            chamadoId, "LUM-2026-000100", StatusChamado.EM_ATENDIMENTO, null,
            "Sem rede na coleta", new UnidadeResumoResponse(UUID.randomUUID(), "U.01 Centro"),
            null, null, "Analista 01", Instant.now(), null, null, null, false,
            List.of(new MensagemPortalResponse(UUID.randomUUID(), CanalOrigem.PORTAL, DirecaoContato.RECEBIDO,
                "Cabo desconectado.", Instant.now(), "Ana Ribeiro"))
        );

        when(solicitanteChamadoService.enviarMensagem(eq(chamadoId), any())).thenReturn(detalhe);

        mockMvc.perform(post("/api/v1/solicitante/chamados/{id}/mensagens", chamadoId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"conteudo": "Cabo desconectado."}
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.mensagens[0].conteudo").value("Cabo desconectado."));
    }

    @Test
    @WithMockUser(username = "ana.ribeiro@lumen.local", roles = "SOLICITANTE")
    void solicitanteAbreChamadoPeloPortalRetornando201() throws Exception {
        UUID categoriaId = UUID.randomUUID();
        UUID chamadoId = UUID.randomUUID();

        when(solicitanteChamadoService.abrirChamado(any()))
            .thenReturn(new ChamadoResponse(chamadoId, "LUM-2026-000901", StatusChamado.ABERTO, Instant.now(), OrigemDado.TESTE));

        mockMvc.perform(post("/api/v1/solicitante/chamados")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"categoria_id": "%s", "descricao": "Monitor da triagem não liga após queda de energia."}
                    """.formatted(categoriaId)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.codigo").value("LUM-2026-000901"));
    }
}
