package com.avandesk.api.usuario.repository;

import com.avandesk.api.usuario.entity.TokenRecuperacaoSenha;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TokenRecuperacaoSenhaRepository extends JpaRepository<TokenRecuperacaoSenha, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM TokenRecuperacaoSenha t JOIN FETCH t.usuario WHERE t.tokenHash = :tokenHash")
    Optional<TokenRecuperacaoSenha> travarPorHash(String tokenHash);

    @Query("""
        SELECT t FROM TokenRecuperacaoSenha t
        WHERE t.usuario.id = :usuarioId AND t.utilizadoEm IS NULL AND t.revogadoEm IS NULL
        """)
    List<TokenRecuperacaoSenha> abertosDoUsuario(UUID usuarioId);

    Optional<TokenRecuperacaoSenha> findFirstByUsuarioIdOrderByCriadoEmDesc(UUID usuarioId);
}
