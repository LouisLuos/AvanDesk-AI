package com.avandesk.api.chamado.controller;

import com.avandesk.api.chamado.dto.AnexoConteudo;
import com.avandesk.api.chamado.dto.AnexoResponse;
import com.avandesk.api.chamado.service.AnexoService;
import com.avandesk.api.core.dto.ApiResponse;
import com.avandesk.api.core.exception.RegraNegocioException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Anexos", description = "Upload seguro com Magic Bytes e visualização auditada de evidências (HU21 / RN01 / RN06)")
public class AnexoController {

    private final AnexoService anexoService;

    @PostMapping(value = "/chamados/{chamadoId}/anexos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ANALISTA_SUPORTE', 'ADMIN', 'SOLICITANTE')")
    @Operation(summary = "Anexa foto ou documento ao chamado (validação de Magic Bytes e limite de 5 MB / 5 anexos)")
    public ResponseEntity<ApiResponse<AnexoResponse>> upload(
        @PathVariable UUID chamadoId,
        @RequestParam("arquivo") MultipartFile arquivo
    ) {
        if (arquivo == null || arquivo.isEmpty()) {
            throw new RegraNegocioException("Nenhum arquivo foi enviado.");
        }
        byte[] bytes;
        try {
            bytes = arquivo.getBytes();
        } catch (IOException ex) {
            throw new RegraNegocioException("Não foi possível ler o arquivo enviado.");
        }
        AnexoResponse salvo = anexoService.upload(chamadoId, arquivo.getOriginalFilename(), bytes);
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.sucesso(HttpStatus.CREATED, "Anexo enviado com sucesso.", salvo));
    }

    @GetMapping("/chamados/{chamadoId}/anexos")
    @PreAuthorize("hasAnyRole('ANALISTA_SUPORTE', 'LIDERANCA_TI', 'ADMIN', 'SOLICITANTE', 'GESTOR_UNIDADE')")
    @Operation(summary = "Lista metadados dos anexos de um chamado (sem expor conteúdo binário)")
    public ResponseEntity<ApiResponse<List<AnexoResponse>>> listar(@PathVariable UUID chamadoId) {
        List<AnexoResponse> anexos = anexoService.listarDoChamado(chamadoId);
        return ResponseEntity.ok(ApiResponse.sucesso(HttpStatus.OK, "Anexos listados com sucesso.", anexos));
    }

    @GetMapping("/anexos/{id}/conteudo")
    @PreAuthorize("hasAnyRole('ANALISTA_SUPORTE', 'SOLICITANTE')")
    @Operation(summary = "Baixa/visualiza conteúdo binário do anexo gravando evento imutável ANEXO_VISUALIZADO (RN06 / M12)")
    public ResponseEntity<byte[]> obterConteudo(@PathVariable UUID id) {
        AnexoConteudo conteudo = anexoService.obterConteudoAuditado(id);

        ContentDisposition disposition = ContentDisposition.inline()
            .filename(conteudo.nomeOriginal(), StandardCharsets.UTF_8)
            .build();

        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(conteudo.mimeType()))
            .contentLength(conteudo.tamanhoBytes())
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
            .header("X-Content-Type-Options", "nosniff")
            .cacheControl(CacheControl.noStore())
            .body(conteudo.conteudo());
    }
}
