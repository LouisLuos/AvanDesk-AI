package com.avandesk.api.dashboard.dto;

import java.util.List;

/**
 * Contrato do endpoint GET /api/v1/dashboard/volume-barras (HU23).
 */
public record VolumeBarrasResponse(
    AgrupamentoVolumeBarras agrupamento,
    long totalGeral,
    List<ItemVolumeBarrasDto> itens
) {

    public record ItemVolumeBarrasDto(
        String chave,
        String rotulo,
        long volume,
        double incidenciaPercentual
    ) {}
}
