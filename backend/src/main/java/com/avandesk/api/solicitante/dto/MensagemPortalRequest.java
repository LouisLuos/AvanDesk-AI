package com.avandesk.api.solicitante.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MensagemPortalRequest(

    @NotBlank(message = "é obrigatório")
    @Size(min = 1, max = 2000, message = "deve ter entre 1 e 2000 caracteres")
    String conteudo
) {
}
