package com.avandesk.api.chamado.dto;

public record AnexoConteudo(
    String nomeOriginal,
    String mimeType,
    long tamanhoBytes,
    byte[] conteudo
) {
}
