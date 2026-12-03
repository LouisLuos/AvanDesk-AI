package com.avandesk.api.usuario.service;

import java.time.Instant;
import java.util.UUID;

public record RecuperacaoSenhaSolicitada(
    UUID usuarioId,
    String nome,
    String email,
    String token,
    Instant expiraEm
) {
}
