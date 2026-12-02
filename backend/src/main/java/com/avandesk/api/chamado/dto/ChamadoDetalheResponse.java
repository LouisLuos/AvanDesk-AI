package com.avandesk.api.chamado.dto;

import com.avandesk.api.catalogo.dto.CategoriaResponse;
import com.avandesk.api.catalogo.dto.SistemaEquipamentoResponse;
import com.avandesk.api.chamado.entity.CanalOrigem;
import com.avandesk.api.chamado.entity.Chamado;
import com.avandesk.api.chamado.entity.Escalonamento;
import com.avandesk.api.chamado.entity.EventoHistorico;
import com.avandesk.api.chamado.entity.MotivoEspera;
import com.avandesk.api.chamado.entity.OrigemDado;
import com.avandesk.api.chamado.entity.Prioridade;
import com.avandesk.api.chamado.entity.RegistroContato;
import com.avandesk.api.chamado.entity.StatusChamado;
import com.avandesk.api.unidade.dto.UnidadeResumoResponse;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Detalhe do chamado (HU02 + HU05 + HU04/HU06): dados, status, responsável, prioridade, contatos e linha do tempo. */
public record ChamadoDetalheResponse(

    UUID id,
    String codigo,
    StatusChamado status,
    MotivoEspera motivoEspera,
    String descricao,
    CanalOrigem canalOrigem,
    UnidadeResumoResponse unidade,
    CategoriaResponse categoria,
    SistemaEquipamentoResponse sistemaEquipamento,
    SolicitanteResponse solicitante,
    ResponsavelResponse responsavel,
    Prioridade prioridade,
    Short severidade,
    Short urgencia,
    Short impactoOperacional,
    Prioridade prioridadeSugerida,
    Prioridade prioridadeFinal,
    String justificativaPrioridade,
    Instant abertoEm,
    Instant primeiraRespostaEm,
    Instant resolvidoEm,
    String resolucao,
    String causaRaiz,
    boolean possivelRecorrencia,
    OrigemDado origemDado,
    ChamadoReferenciaResponse chamadoPrincipal,
    List<ChamadoReferenciaResponse> chamadosMesclados,
    List<RegistroContatoResponse> registrosContato,
    List<EscalonamentoResponse> escalonamentos,
    List<EventoHistoricoResponse> historico,
    Long versao
) {

    public ChamadoDetalheResponse(
        UUID id, String codigo, StatusChamado status, MotivoEspera motivoEspera, String descricao,
        CanalOrigem canalOrigem, UnidadeResumoResponse unidade, CategoriaResponse categoria,
        SistemaEquipamentoResponse sistemaEquipamento, SolicitanteResponse solicitante,
        ResponsavelResponse responsavel, Prioridade prioridade, Short severidade, Short urgencia,
        Short impactoOperacional, Prioridade prioridadeSugerida, Prioridade prioridadeFinal,
        String justificativaPrioridade, Instant abertoEm, Instant primeiraRespostaEm, Instant resolvidoEm,
        String resolucao, String causaRaiz, boolean possivelRecorrencia, OrigemDado origemDado,
        ChamadoReferenciaResponse chamadoPrincipal, List<ChamadoReferenciaResponse> chamadosMesclados,
        List<RegistroContatoResponse> registrosContato, List<EscalonamentoResponse> escalonamentos,
        List<EventoHistoricoResponse> historico
    ) {
        this(id, codigo, status, motivoEspera, descricao, canalOrigem, unidade, categoria, sistemaEquipamento,
            solicitante, responsavel, prioridade, severidade, urgencia, impactoOperacional, prioridadeSugerida,
            prioridadeFinal, justificativaPrioridade, abertoEm, primeiraRespostaEm, resolvidoEm, resolucao, causaRaiz,
            possivelRecorrencia, origemDado, chamadoPrincipal, chamadosMesclados, registrosContato, escalonamentos,
            historico, 0L);
    }

    /**
     * As listas já chegam carregadas e ordenadas via consultas dedicadas (com {@code @EntityGraph} / projeção),
     * evitando Lazy Loading e N+1 durante a montagem do DTO.
     */
    public static ChamadoDetalheResponse de(
        Chamado chamado,
        List<ChamadoReferenciaResponse> mesclados,
        List<RegistroContato> contatos,
        List<Escalonamento> escalonamentos,
        List<EventoHistorico> eventos
    ) {
        return new ChamadoDetalheResponse(
            chamado.getId(),
            chamado.getCodigo(),
            chamado.getStatus(),
            chamado.getMotivoEspera(),
            chamado.getDescricao(),
            chamado.getCanalOrigem(),
            UnidadeResumoResponse.de(chamado.getUnidade()),
            chamado.getCategoria() == null ? null : CategoriaResponse.de(chamado.getCategoria()),
            chamado.getSistemaEquipamento() == null
                ? null
                : SistemaEquipamentoResponse.de(chamado.getSistemaEquipamento()),
            SolicitanteResponse.de(chamado.getSolicitante()),
            ResponsavelResponse.de(chamado.getResponsavel()),
            chamado.getPrioridadeFinal(),
            chamado.getSeveridade(),
            chamado.getUrgencia(),
            chamado.getImpactoOperacional(),
            chamado.getPrioridadeSugerida(),
            chamado.getPrioridadeFinal(),
            chamado.getJustificativaPrioridade(),
            chamado.getAbertoEm(),
            chamado.getPrimeiraRespostaEm(),
            chamado.getResolvidoEm(),
            chamado.getResolucao(),
            chamado.getCausaRaiz(),
            chamado.isPossivelRecorrencia(),
            chamado.getOrigemDado(),
            ChamadoReferenciaResponse.de(chamado.getChamadoPrincipal()),
            mesclados,
            contatos.stream().map(RegistroContatoResponse::de).toList(),
            escalonamentos.stream().map(EscalonamentoResponse::de).toList(),
            eventos.stream().map(EventoHistoricoResponse::de).toList(),
            chamado.getVersao()
        );
    }
}
