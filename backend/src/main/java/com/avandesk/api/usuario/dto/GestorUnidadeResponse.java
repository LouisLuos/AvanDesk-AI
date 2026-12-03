package com.avandesk.api.usuario.dto;

import com.avandesk.api.unidade.dto.UnidadeResumoResponse;
import com.avandesk.api.usuario.entity.Usuario;

import java.time.Instant;
import java.util.UUID;

public record GestorUnidadeResponse(
    UUID id,
    String nome,
    String email,
    boolean ativo,
    UnidadeResumoResponse unidade,
    Instant criadoEm
) {

    public static GestorUnidadeResponse de(Usuario usuario) {
        return new GestorUnidadeResponse(
            usuario.getId(),
            usuario.getNome(),
            usuario.getEmail(),
            usuario.isAtivo(),
            usuario.getUnidade() == null ? null : UnidadeResumoResponse.de(usuario.getUnidade()),
            usuario.getCriadoEm()
        );
    }
}
