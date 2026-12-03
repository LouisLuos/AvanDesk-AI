package com.avandesk.api.dashboard.dto;

import java.util.List;

/**
 * Contrato do endpoint GET /api/v1/dashboard/distribuicao-prioridades (HU23).
 */
public record DistribuicaoPrioridadesResponse(
    long totalGeral,
    List<ItemPrioridadeDto> itens
) {

    public record ItemPrioridadeDto(
        String prioridade,
        String codigo,
        String rotulo,
        long quantidade,
        double percentual
    ) {}
}
