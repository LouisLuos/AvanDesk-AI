package com.avandesk.api.chamado.repository;

import com.avandesk.api.chamado.entity.Anexo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AnexoRepository extends JpaRepository<Anexo, UUID> {

    @Query("""
        SELECT a FROM Anexo a
        JOIN FETCH a.enviadoPor
        WHERE a.chamado.id = :chamadoId
        ORDER BY a.criadoEm ASC
        """)
    List<Anexo> findByChamadoIdOrderByCriadoEmAsc(@Param("chamadoId") UUID chamadoId);

    long countByChamadoId(UUID chamadoId);

    @Query("""
        SELECT a FROM Anexo a
        JOIN FETCH a.chamado c
        JOIN FETCH c.solicitante s
        LEFT JOIN FETCH s.usuario
        JOIN FETCH c.criadoPor
        JOIN FETCH a.enviadoPor
        WHERE a.id = :id
        """)
    Optional<Anexo> findDetalheParaAuditoriaById(@Param("id") UUID id);
}
