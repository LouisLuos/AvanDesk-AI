package com.avandesk.api.usuario.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RedefinirSenhaRequest(
    @NotBlank(message = "é obrigatório")
    @Size(max = 256, message = "é inválido")
    String token,

    @NotBlank(message = "é obrigatória")
    @Size(max = 72, message = "deve ter no máximo 72 caracteres")
    String novaSenha
) {
}
