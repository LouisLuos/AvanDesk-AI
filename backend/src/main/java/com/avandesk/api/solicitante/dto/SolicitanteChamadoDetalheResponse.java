package com.avandesk.api.solicitante.dto;

import com.avandesk.api.catalogo.dto.CategoriaResponse;
import com.avandesk.api.catalogo.dto.SistemaEquipamentoResponse;
import com.avandesk.api.chamado.entity.Chamado;
import com.avandesk.api.chamado.entity.MotivoEspera;
import com.avandesk.api.chamado.entity.RegistroContato;
import com.avandesk.api.chamado.entity.StatusChamado;
import com.avandesk.api.chamado.service.ChamadoService;
import com.avandesk.api.unidade.dto.UnidadeResumoResponse;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Visão higienizada do chamado para o perfil SOLICITANTE (HU18):
 * omite campos internos de TI (notas internas, matriz 3D, causa raiz, escalonamentos).
 */
public record SolicitanteChamadoDetalheResponse(
    UUID id,
    String codigo,
    StatusChamado status,
    MotivoEspera motivoEspera,
    String descricao,
    UnidadeResumoResponse unidade,
    CategoriaResponse categoria,
    SistemaEquipamentoResponse sistemaEquipamento,
    String responsavelNome,
    Instant abertoEm,
    Instant resolvidoEm,
    Instant fechadoEm,
    String resolucao,
    boolean podeReabrirOuConfirmar,
    List<MensagemPortalResponse> mensagens
) {
    public static SolicitanteChamadoDetalheResponse de(Chamado chamado, List<RegistroContato> mensagensPublicas, Instant agora) {
        boolean dentroPrazo = chamado.getStatus() == StatusChamado.RESOLVIDO
            && (chamado.getResolvidoEm() == null || !agora.isAfter(chamado.getResolvidoEm().plus(ChamadoService.PRAZO_REABERTURA)));

        return new SolicitanteChamadoDetalheResponse(
            chamado.getId(),
            chamado.getCodigo(),
            chamado.getStatus(),
            chamado.getMotivoEspera(),
            chamado.getDescricao(),
            UnidadeResumoResponse.de(chamado.getUnidade()),
            chamado.getCategoria() == null ? null : CategoriaResponse.de(chamado.getCategoria()),
            chamado.getSistemaEquipamento() == null ? null : SistemaEquipamentoResponse.de(chamado.getSistemaEquipamento()),
            chamado.getResponsavel() == null ? null : chamado.getResponsavel().getNome(),
            chamado.getAbertoEm(),
            chamado.getResolvidoEm(),
            chamado.getFechadoEm(),
            chamado.getResolucao(),
            dentroPrazo,
            mensagensPublicas.stream().map(MensagemPortalResponse::de).toList()
        );
    }
}
