package com.avandesk.api.chamado.repository;

import com.avandesk.api.chamado.entity.Solicitante;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface SolicitanteRepository extends JpaRepository<Solicitante, UUID> {

    Optional<Solicitante> findByEmail(String email);

    Optional<Solicitante> findByUsuarioId(UUID usuarioId);
}
