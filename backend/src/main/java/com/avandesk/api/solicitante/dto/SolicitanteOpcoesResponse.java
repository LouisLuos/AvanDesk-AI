package com.avandesk.api.solicitante.dto;

import com.avandesk.api.catalogo.dto.CategoriaResponse;
import com.avandesk.api.catalogo.dto.SistemaEquipamentoResponse;
import com.avandesk.api.unidade.dto.UnidadeResumoResponse;

import java.util.List;
import java.util.UUID;

public record SolicitanteOpcoesResponse(
    UUID unidadePadraoId,
    List<UnidadeResumoResponse> unidades,
    List<CategoriaResponse> categorias,
    List<SistemaEquipamentoResponse> sistemasEquipamentos
) {
}
