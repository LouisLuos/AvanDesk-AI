package com.avandesk.api.dashboard.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Contrato do endpoint GET /api/v1/dashboard/resumo (HU23).
 * Entrega os 5 cards de KPI do topo e os metadados de escopo aplicados.
 */
public record DashboardResumoResponse(
    PeriodoEscopoDto periodo,
    long totalEmAberto,
    double percentualResolvidoNoPrazo,
    long totalResolvidosAvaliados,
    long totalEstourados,
    double tempoMedioPrimeiraRespostaSegundos,
    double tempoMedioResolucaoSegundos
) {

    public record PeriodoEscopoDto(
        Instant inicio,
        Instant fim,
        UUID unidadeIdEfetivo,
        String unidadeNomeEfetivo
    ) {}
}
