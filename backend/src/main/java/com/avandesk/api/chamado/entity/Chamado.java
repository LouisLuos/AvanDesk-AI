package com.avandesk.api.chamado.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PostLoad;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;
import com.avandesk.api.catalogo.entity.Categoria;
import com.avandesk.api.catalogo.entity.SistemaEquipamento;
import com.avandesk.api.unidade.entity.Unidade;
import com.avandesk.api.usuario.entity.Usuario;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "chamados")
@Getter
@Setter
@NoArgsConstructor
public class Chamado {

    public static final int MINIMO_JUSTIFICATIVA_REATRIBUICAO = 15;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Version
    @Column(nullable = false)
    private Long versao;

    @Column(nullable = false, updatable = false)
    private String codigo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidade_id", nullable = false)
    private Unidade unidade;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "solicitante_id", nullable = false)
    private Solicitante solicitante;

    @Enumerated(EnumType.STRING)
    @Column(name = "canal_origem", nullable = false)
    private CanalOrigem canalOrigem;

    @Column(nullable = false)
    private String descricao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "categoria_id")
    private Categoria categoria;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sistema_equipamento_id")
    private SistemaEquipamento sistemaEquipamento;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatusChamado status = StatusChamado.ABERTO;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "criado_por_id", nullable = false, updatable = false)
    private Usuario criadoPor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "responsavel_id")
    private Usuario responsavel;

    private Short severidade;

    private Short urgencia;

    @Column(name = "impacto_operacional")
    private Short impactoOperacional;

    @Enumerated(EnumType.STRING)
    @Column(name = "prioridade_sugerida")
    private Prioridade prioridadeSugerida;

    @Enumerated(EnumType.STRING)
    @Column(name = "prioridade_final")
    private Prioridade prioridadeFinal;

    @Column(name = "justificativa_prioridade")
    private String justificativaPrioridade;

    @Enumerated(EnumType.STRING)
    @Column(name = "motivo_espera")
    private MotivoEspera motivoEspera;

    @Column(name = "espera_iniciada_em")
    private Instant esperaIniciadaEm;

    @Column(name = "aberto_em", nullable = false, updatable = false)
    private Instant abertoEm = Instant.now();

    @Column(name = "registro_iniciado_em")
    private Instant registroIniciadoEm;

    @Column(name = "primeira_resposta_em")
    private Instant primeiraRespostaEm;

    public void registrarPrimeiraRespostaSePendente(Instant instante) {
        if (this.primeiraRespostaEm == null) {
            this.primeiraRespostaEm = instante;
        }
    }

    /**
     * Quando o chamado aguarda retorno do solicitante (AGUARDANDO / SOLICITANTE) e ele responde
     * na thread do portal, destrava o atendimento automaticamente (HU18 / T18.2).
     *
     * @return true se o status transitou de AGUARDANDO para EM_ATENDIMENTO.
     */
    public boolean destravarEsperaPorRetornoDoSolicitante() {
        if (this.status == StatusChamado.AGUARDANDO && this.motivoEspera == MotivoEspera.SOLICITANTE) {
            this.status = StatusChamado.EM_ATENDIMENTO;
            this.motivoEspera = null;
            this.esperaIniciadaEm = null;
            return true;
        }
        return false;
    }

    /**
     * Reabertura iniciada pelo solicitante na thread quando o problema persiste (HU18 / RN20).
     */
    public void reabrirPeloSolicitante(String motivo, Instant agora, java.time.Duration prazoReabertura) {
        if (this.status != StatusChamado.RESOLVIDO) {
            throw new com.avandesk.api.core.exception.OperacaoNaoPermitidaException(
                "Só é possível reabrir um chamado que esteja com status RESOLVIDO.");
        }
        if (motivo == null || motivo.isBlank()) {
            throw new com.avandesk.api.core.exception.OperacaoNaoPermitidaException(
                "Descreva o motivo pelo qual o problema persiste para reabrir o chamado.");
        }
        if (this.resolvidoEm != null && agora.isAfter(this.resolvidoEm.plus(prazoReabertura))) {
            throw new com.avandesk.api.core.exception.OperacaoNaoPermitidaException(
                "O prazo de %d dias para reabrir terminou. Abra um novo chamado."
                    .formatted(prazoReabertura.toDays()));
        }
        this.status = StatusChamado.REABERTO;
        this.resolvidoEm = null;
    }

    /**
     * Confirmação explícita de solução pelo solicitante, encerrando o chamado como FECHADO (HU18 / RN20).
     */
    public void confirmarSolucaoPeloSolicitante(Instant agora) {
        if (this.status != StatusChamado.RESOLVIDO) {
            throw new com.avandesk.api.core.exception.OperacaoNaoPermitidaException(
                "Só é possível confirmar a solução de um chamado RESOLVIDO (status atual: %s)."
                    .formatted(this.status));
        }
        this.status = StatusChamado.FECHADO;
        this.fechadoEm = agora;
    }

    /**
     * Atribui ou reatribui o responsável do chamado (HU12 / HU19).
     * Exige justificativa com mínimo de 15 caracteres sempre que o chamado já possuir um responsável.
     */
    public Usuario atribuirResponsavel(Usuario novoResponsavel, String justificativa) {
        if (this.status.encerrado()) {
            throw new com.avandesk.api.core.exception.OperacaoNaoPermitidaException(
                "Não é possível atribuir um chamado com status %s.".formatted(this.status));
        }
        Usuario anterior = this.responsavel;
        if (anterior != null && anterior.getId().equals(novoResponsavel.getId())) {
            throw new com.avandesk.api.core.exception.OperacaoNaoPermitidaException(
                "O chamado já está com este responsável.");
        }
        if (anterior != null) {
            String texto = justificativa == null ? "" : justificativa.trim();
            if (texto.length() < MINIMO_JUSTIFICATIVA_REATRIBUICAO) {
                throw new com.avandesk.api.core.exception.OperacaoNaoPermitidaException(
                    "A reatribuição de um chamado já atribuído exige justificativa com no mínimo %d caracteres."
                        .formatted(MINIMO_JUSTIFICATIVA_REATRIBUICAO));
            }
        }
        this.responsavel = novoResponsavel;
        return anterior;
    }

    @Column(name = "resolvido_em")
    private Instant resolvidoEm;

    /**
     * Aplica a triagem pela Matriz 3D (HU04 / RF-009 / RF-010).
     * Garante a invariante de que divergências entre a prioridade sugerida e a final
     * exigem justificativa obrigatória (constraint ck_chamados_justificativa).
     */
    public void aplicarTriagemPrioridade(Prioridade sugerida, Prioridade finalDefinida, String justificativa,
                                         Short severidade, Short urgencia, Short impactoOperacional) {
        if (finalDefinida != null && finalDefinida != sugerida) {
            if (justificativa == null || justificativa.trim().isBlank()) {
                throw new com.avandesk.api.core.exception.OperacaoNaoPermitidaException(
                    "É obrigatório informar uma justificativa ao definir uma prioridade final diferente da sugerida pela Matriz 3D."
                );
            }
        }
        this.severidade = severidade;
        this.urgencia = urgencia;
        this.impactoOperacional = impactoOperacional;
        this.prioridadeSugerida = sugerida;
        this.prioridadeFinal = finalDefinida != null ? finalDefinida : sugerida;
        this.justificativaPrioridade = justificativa;
    }

    @Column(name = "fechado_em")
    private Instant fechadoEm;

    private String resolucao;

    @Column(name = "causa_raiz")
    private String causaRaiz;

    @Column(name = "possivel_recorrencia", nullable = false)
    private boolean possivelRecorrencia = false;

    @Column(name = "motivo_cancelamento")
    private String motivoCancelamento;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "chamado_principal_id")
    private Chamado chamadoPrincipal;

    @Enumerated(EnumType.STRING)
    @Column(name = "origem_dado", nullable = false, updatable = false)
    private OrigemDado origemDado;

    @OneToMany(mappedBy = "chamado")
    @OrderBy("enviadoEm ASC")
    private List<Escalonamento> escalonamentos = new ArrayList<>();

    @OneToMany(mappedBy = "chamadoPrincipal")
    @OrderBy("abertoEm ASC")
    private List<Chamado> chamadosMesclados = new ArrayList<>();

    @Transient
    @Setter(AccessLevel.NONE)
    private StatusChamado statusAoCarregar;

    @PostLoad
    void lembrarStatusAoCarregar() {
        this.statusAoCarregar = this.status;
    }
}
