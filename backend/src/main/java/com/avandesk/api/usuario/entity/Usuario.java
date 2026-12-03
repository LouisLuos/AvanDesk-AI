package com.avandesk.api.usuario.entity;

import com.avandesk.api.unidade.entity.Unidade;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Entity
@Table(name = "usuarios")
@Getter
@Setter
@NoArgsConstructor
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String nome;

    @Column(nullable = false)
    private String email;

    @Column(name = "senha_hash", nullable = false)
    private String senhaHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PerfilUsuario perfil;

    @Column(nullable = false)
    private boolean ativo = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_conta", nullable = false)
    private StatusConta statusConta = StatusConta.ATIVA;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "unidade_id")
    private Unidade unidade;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "usuario_unidades",
        joinColumns = @JoinColumn(name = "usuario_id"),
        inverseJoinColumns = @JoinColumn(name = "unidade_id")
    )
    private Set<Unidade> unidadesGerenciadas = new LinkedHashSet<>();

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm = Instant.now();

    public boolean podeEntrar() {
        return ativo && statusConta == StatusConta.ATIVA;
    }

    public boolean ehGestorUnidade() {
        return perfil == PerfilUsuario.GESTOR_UNIDADE;
    }

    public Set<UUID> idsUnidadesGerenciadas() {
        if (unidadesGerenciadas == null || unidadesGerenciadas.isEmpty()) {
            return Set.of();
        }
        return unidadesGerenciadas.stream()
            .filter(u -> u != null && u.getId() != null)
            .map(Unidade::getId)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public boolean gerenciaUnidade(UUID unidadeId) {
        return unidadeId != null && idsUnidadesGerenciadas().contains(unidadeId);
    }
}
