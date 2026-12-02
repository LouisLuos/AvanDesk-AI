package com.avandesk.api.solicitante.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record SolicitanteChamadoRequest(

    UUID unidadeId,

    @NotBlank(message = "é obrigatório")
    @Size(min = 10, max = 2000, message = "deve ter entre 10 e 2000 caracteres")
    String descricao,

    @NotNull(message = "é obrigatório")
    UUID categoriaId,

    UUID sistemaEquipamentoId
) {
}
