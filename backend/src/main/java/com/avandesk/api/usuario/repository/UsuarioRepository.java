package com.avandesk.api.usuario.repository;

import com.avandesk.api.usuario.entity.PerfilUsuario;
import com.avandesk.api.usuario.entity.Usuario;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UsuarioRepository extends JpaRepository<Usuario, UUID> {

    @EntityGraph(attributePaths = "unidadesGerenciadas")
    Optional<Usuario> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByEmailAndIdNot(String email, UUID id);

    List<Usuario> findByPerfilOrderByNomeAsc(PerfilUsuario perfil);

    List<Usuario> findByPerfilAndAtivoOrderByNomeAsc(PerfilUsuario perfil, boolean ativo);

    @EntityGraph(attributePaths = "unidade")
    List<Usuario> findWithUnidadeByPerfilOrderByNomeAsc(PerfilUsuario perfil);

    @EntityGraph(attributePaths = "unidade")
    List<Usuario> findWithUnidadeByPerfilAndAtivoOrderByNomeAsc(PerfilUsuario perfil, boolean ativo);
}
