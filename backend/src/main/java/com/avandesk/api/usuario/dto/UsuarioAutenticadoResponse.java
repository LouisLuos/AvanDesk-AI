package com.avandesk.api.usuario.dto;

import com.avandesk.api.unidade.entity.Unidade;
import com.avandesk.api.usuario.entity.PerfilUsuario;
import com.avandesk.api.usuario.entity.Usuario;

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
        Unidade unidade = usuario.getUnidade();
        List<UnidadeGerenciadaResponse> unidades = (unidade != null && unidade.isAtivo())
            ? List.of(new UnidadeGerenciadaResponse(unidade.getId(), unidade.getNome(), unidade.getIdentificacao()))
            : List.of();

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
