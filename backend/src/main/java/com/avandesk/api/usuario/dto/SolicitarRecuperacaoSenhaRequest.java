package com.avandesk.api.usuario.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SolicitarRecuperacaoSenhaRequest(
    @NotBlank(message = "é obrigatório")
    @Size(max = 254, message = "deve ter no máximo 254 caracteres")
    String email
) {
}
