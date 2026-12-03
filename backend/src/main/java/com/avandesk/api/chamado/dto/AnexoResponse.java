package com.avandesk.api.chamado.dto;

import com.avandesk.api.chamado.entity.Anexo;

import java.time.Instant;
import java.util.UUID;

public record AnexoResponse(
    UUID id,
    UUID chamadoId,
    String nomeOriginal,
    String mimeType,
    long tamanhoBytes,
    String hashSha256,
    String enviadoPorNome,
    Instant criadoEm
) {
    public static AnexoResponse de(Anexo anexo) {
        return new AnexoResponse(
            anexo.getId(),
            anexo.getChamado().getId(),
            anexo.getNomeOriginal(),
            anexo.getMimeType(),
            anexo.getTamanhoBytes(),
            anexo.getHashSha256(),
            anexo.getEnviadoPor() != null ? anexo.getEnviadoPor().getNome() : null,
            anexo.getCriadoEm()
        );
    }
}
