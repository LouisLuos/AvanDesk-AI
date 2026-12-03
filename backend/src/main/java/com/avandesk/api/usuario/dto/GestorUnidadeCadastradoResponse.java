package com.avandesk.api.usuario.dto;

public record GestorUnidadeCadastradoResponse(
    GestorUnidadeResponse gestor,
    String senhaTemporaria
) {
}
