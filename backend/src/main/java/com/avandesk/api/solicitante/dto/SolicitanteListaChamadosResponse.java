package com.avandesk.api.solicitante.dto;

import java.util.List;

public record SolicitanteListaChamadosResponse(
    List<SolicitanteChamadoResumoResponse> itens,
    int pagina,
    int tamanho,
    long totalItens,
    int totalPaginas
) {
}
