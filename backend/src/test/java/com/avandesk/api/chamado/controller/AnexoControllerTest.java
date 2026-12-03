package com.avandesk.api.chamado.controller;

import com.avandesk.api.chamado.dto.AnexoConteudo;
import com.avandesk.api.chamado.dto.AnexoResponse;
import com.avandesk.api.chamado.service.AnexoService;
import com.avandesk.api.core.config.SecurityConfig;
import com.avandesk.api.core.exception.GlobalExceptionHandler;
import com.avandesk.api.core.exception.TipoArquivoNaoSuportadoException;
import com.avandesk.api.usuario.repository.UsuarioRepository;
import com.avandesk.api.usuario.service.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AnexoController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class AnexoControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AnexoService anexoService;

    @MockitoBean
    private UsuarioRepository usuarioRepository;

    @MockitoBean
    private JwtService jwtService;

    @Test
    @WithMockUser(username = "analista1@lumen.local", roles = "ANALISTA_SUPORTE")
    void qa406DeveRetornar415QuandoArquivoDisfarcadoFalhaNoMagicBytes() throws Exception {
        UUID chamadoId = UUID.randomUUID();
        MockMultipartFile exeDisfarcado = new MockMultipartFile(
            "arquivo", "virus.png", "image/png", new byte[]{0x4D, 0x5A, 0x00, 0x01});

        when(anexoService.upload(eq(chamadoId), eq("virus.png"), any(byte[].class)))
            .thenThrow(new TipoArquivoNaoSuportadoException("Assinatura binária inválida."));

        mockMvc.perform(multipart("/api/v1/chamados/{id}/anexos", chamadoId).file(exeDisfarcado))
            .andExpect(status().isUnsupportedMediaType())
            .andExpect(jsonPath("$.status_code").value(415));
    }

    @Test
    @WithMockUser(username = "analista1@lumen.local", roles = "ANALISTA_SUPORTE")
    void deveRetornar201AoEnviarAnexoValido() throws Exception {
        UUID chamadoId = UUID.randomUUID();
        UUID anexoId = UUID.randomUUID();
        byte[] png = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        MockMultipartFile arquivo = new MockMultipartFile("arquivo", "print.png", "image/png", png);

        when(anexoService.upload(eq(chamadoId), eq("print.png"), any(byte[].class)))
            .thenReturn(new AnexoResponse(anexoId, chamadoId, "print.png", "image/png", png.length, "a".repeat(64), "Analista 01", Instant.now()));

        mockMvc.perform(multipart("/api/v1/chamados/{id}/anexos", chamadoId).file(arquivo))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.nome_original").value("print.png"));
    }

    @Test
    @WithMockUser(username = "analista1@lumen.local", roles = "ANALISTA_SUPORTE")
    void qa408AnalistaBaixaAnexoComHeadersDeSeguranca() throws Exception {
        UUID anexoId = UUID.randomUUID();
        byte[] png = {(byte) 0x89, 0x50, 0x4E, 0x47};
        when(anexoService.obterConteudoAuditado(anexoId))
            .thenReturn(new AnexoConteudo("print.png", "image/png", png.length, png));

        mockMvc.perform(get("/api/v1/anexos/{id}/conteudo", anexoId))
            .andExpect(status().isOk())
            .andExpect(header().string("X-Content-Type-Options", "nosniff"))
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(content().contentType("image/png"))
            .andExpect(content().bytes(png));
    }

    @Test
    @WithMockUser(username = "lideranca@lumen.local", roles = "LIDERANCA_TI")
    void qa408LiderancaTiRecebe403AoTentarBaixarAnexo() throws Exception {
        UUID anexoId = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/anexos/{id}/conteudo", anexoId))
            .andExpect(status().isForbidden());
    }
}
