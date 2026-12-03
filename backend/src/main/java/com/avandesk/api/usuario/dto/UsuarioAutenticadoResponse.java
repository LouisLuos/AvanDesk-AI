package com.avandesk.api.usuario.dto;

import com.avandesk.api.unidade.entity.Unidade;
import com.avandesk.api.usuario.entity.PerfilUsuario;
import com.avandesk.api.usuario.entity.Usuario;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public record UsuarioAutenticadoResponse(
    UUID id,
    String nome,
    String email,
    PerfilUsuario perfil,
    List<UnidadeGerenciadaResponse> unidades
) {

    public UsuarioAutenticadoResponse(UUID id, String nome, String email, PerfilUsuario perfil) {
        this(id, nome, email, perfil, List.of());
    }

    public static UsuarioAutenticadoResponse de(Usuario usuario) {
        List<UnidadeGerenciadaResponse> unidades = usuario.getUnidadesGerenciadas() == null
            ? List.of()
            : usuario.getUnidadesGerenciadas().stream()
                .filter(Unidade::isAtivo)
                .sorted(Comparator.comparing(Unidade::getNome, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .map(u -> new UnidadeGerenciadaResponse(u.getId(), u.getNome(), u.getIdentificacao()))
                .toList();

        return new UsuarioAutenticadoResponse(
            usuario.getId(),
            usuario.getNome(),
            usuario.getEmail(),
            usuario.getPerfil(),
            unidades
        );
    }

    public record UnidadeGerenciadaResponse(
        UUID id,
        String nome,
        String identificacao
    ) {
    }
}
