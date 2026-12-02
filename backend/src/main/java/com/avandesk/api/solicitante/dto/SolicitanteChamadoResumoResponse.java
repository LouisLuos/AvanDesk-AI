package com.avandesk.api.solicitante.dto;

import com.avandesk.api.catalogo.dto.CategoriaResponse;
import com.avandesk.api.chamado.entity.Chamado;
import com.avandesk.api.chamado.entity.MotivoEspera;
import com.avandesk.api.chamado.entity.StatusChamado;
import com.avandesk.api.unidade.dto.UnidadeResumoResponse;

import java.time.Instant;
import java.util.UUID;

public record SolicitanteChamadoResumoResponse(
    UUID id,
    String codigo,
    String titulo,
    UnidadeResumoResponse unidade,
    CategoriaResponse categoria,
    StatusChamado status,
    MotivoEspera motivoEspera,
    String responsavelNome,
    Instant abertoEm,
    Instant resolvidoEm,
    Instant atualizadoEm
) {
    private static final int TAMANHO_TITULO = 80;

    public static SolicitanteChamadoResumoResponse de(Chamado chamado, Instant ultimaAtualizacao) {
        return new SolicitanteChamadoResumoResponse(
            chamado.getId(),
            chamado.getCodigo(),
            resumirTitulo(chamado.getDescricao()),
            UnidadeResumoResponse.de(chamado.getUnidade()),
            chamado.getCategoria() == null ? null : CategoriaResponse.de(chamado.getCategoria()),
            chamado.getStatus(),
            chamado.getMotivoEspera(),
            chamado.getResponsavel() == null ? null : chamado.getResponsavel().getNome(),
            chamado.getAbertoEm(),
            chamado.getResolvidoEm(),
            ultimaAtualizacao != null ? ultimaAtualizacao : chamado.getAbertoEm()
        );
    }

    private static String resumirTitulo(String descricao) {
        String primeiraLinha = descricao == null ? "" : descricao.strip().lines().findFirst().orElse("").strip();
        if (primeiraLinha.length() <= TAMANHO_TITULO) {
            return primeiraLinha;
        }
        return primeiraLinha.substring(0, TAMANHO_TITULO - 1).stripTrailing() + "…";
    }
}
