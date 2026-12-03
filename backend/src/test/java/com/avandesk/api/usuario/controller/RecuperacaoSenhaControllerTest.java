package com.avandesk.api.usuario.controller;

import com.avandesk.api.core.config.SecurityConfig;
import com.avandesk.api.core.exception.TokenVerificacaoInvalidoException;
import com.avandesk.api.core.exception.TokenVerificacaoInvalidoException.Motivo;
import com.avandesk.api.usuario.repository.UsuarioRepository;
import com.avandesk.api.usuario.service.JwtService;
import com.avandesk.api.usuario.service.RecuperacaoSenhaService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RecuperacaoSenhaController.class)
@Import(SecurityConfig.class)
class RecuperacaoSenhaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RecuperacaoSenhaService recuperacaoSenhaService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private UsuarioRepository usuarioRepository;

    @Test
    void deveResponder202NoEsqueciSenhaSemAutenticacao() throws Exception {
        mockMvc.perform(post("/api/v1/auth/esqueci-senha")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ana.souza@lumen.local\"}"))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.status_code").value(202));

        verify(recuperacaoSenhaService).solicitar("ana.souza@lumen.local");
    }

    @Test
    void deveResponder200AoRedefinirSenhaComSucesso() throws Exception {
        mockMvc.perform(post("/api/v1/auth/redefinir-senha")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"abc123\",\"nova_senha\":\"NovaSenha@2026\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status_code").value(200));

        verify(recuperacaoSenhaService).redefinir("abc123", "NovaSenha@2026");
    }

    @Test
    void deveResponder422ComCodigoDoMotivoQuandoTokenExpirado() throws Exception {
        doThrow(new TokenVerificacaoInvalidoException(Motivo.TOKEN_EXPIRADO, "Link expirado."))
            .when(recuperacaoSenhaService).redefinir("expirado", "NovaSenha@2026");

        mockMvc.perform(post("/api/v1/auth/redefinir-senha")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"expirado\",\"nova_senha\":\"NovaSenha@2026\"}"))
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.errors[0]").value("TOKEN_EXPIRADO"));
    }
}
