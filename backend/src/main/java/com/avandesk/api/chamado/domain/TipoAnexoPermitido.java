package com.avandesk.api.chamado.domain;

import java.util.List;

/**
 * Tipos de arquivos essenciais permitidos em anexos de chamados (HU21 / RN01).
 */
public enum TipoAnexoPermitido {

    JPEG("image/jpeg", "jpg", List.of("jpg", "jpeg")),
    PNG("image/png", "png", List.of("png")),
    WEBP("image/webp", "webp", List.of("webp")),
    PDF("application/pdf", "pdf", List.of("pdf")),
    XLSX("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx", List.of("xlsx")),
    XLS("application/vnd.ms-excel", "xls", List.of("xls"));

    private final String mimeType;
    private final String extensaoPadrao;
    private final List<String> extensoesAceitas;

    TipoAnexoPermitido(String mimeType, String extensaoPadrao, List<String> extensoesAceitas) {
        this.mimeType = mimeType;
        this.extensaoPadrao = extensaoPadrao;
        this.extensoesAceitas = extensoesAceitas;
    }

    public String getMimeType() {
        return mimeType;
    }

    public String getExtensaoPadrao() {
        return extensaoPadrao;
    }

    public boolean aceitaExtensao(String extensaoLower) {
        return extensoesAceitas.contains(extensaoLower);
    }
}
