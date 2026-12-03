package com.avandesk.api.chamado.dto;

import com.avandesk.api.chamado.entity.CanalOrigem;
import com.avandesk.api.chamado.entity.Prioridade;
import com.avandesk.api.chamado.entity.StatusChamado;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Filtros da fila de chamados (HU14 / HU20). Todos são opcionais e se somam: cada um informado restringe mais
 * o resultado. O filtro "meus chamados" já chega aqui convertido em {@code responsavelId}, e o escopo de
 * {@code GESTOR_UNIDADE} é aplicado em {@code unidadeIdsPermitidas}.
 *
 * @param status               um ou mais status aceitos; vazio ou nulo não filtra
 * @param semResponsavel       quando true, só chamados com {@code responsavel_id IS NULL}
 * @param semPrioridade        quando true, só chamados ainda sem prioridade final (aguardando triagem)
 * @param codigo               código parcial ou exato do chamado (ex.: {@code 000127} ou {@code LUM-AAAA-NNNNNN}), sem diferenciar maiúsculas
 * @param unidadeIdsPermitidas escopo obrigatório de unidades do gestor (nulo para perfis sem restrição)
 */
public record FiltroChamados(
    List<StatusChamado> status,
    UUID unidadeId,
    Prioridade prioridade,
    CanalOrigem canalOrigem,
    UUID responsavelId,
    boolean semResponsavel,
    boolean semPrioridade,
    String codigo,
    Collection<UUID> unidadeIdsPermitidas
) {

    public FiltroChamados(
        List<StatusChamado> status,
        UUID unidadeId,
        Prioridade prioridade,
        CanalOrigem canalOrigem,
        UUID responsavelId,
        boolean semResponsavel,
        boolean semPrioridade,
        String codigo
    ) {
        this(status, unidadeId, prioridade, canalOrigem, responsavelId, semResponsavel, semPrioridade, codigo, null);
    }

    /** Mesmo filtro, sem o status: usado para contar os chamados de cada status (cartões do topo). */
    public FiltroChamados semStatus() {
        return new FiltroChamados(null, unidadeId, prioridade, canalOrigem, responsavelId, semResponsavel,
            semPrioridade, codigo, unidadeIdsPermitidas);
    }

    /** Mesmo filtro, restrito a um responsável (usado pelo "meus chamados"). */
    public FiltroChamados comResponsavel(UUID responsavel) {
        return new FiltroChamados(status, unidadeId, prioridade, canalOrigem, responsavel, semResponsavel,
            semPrioridade, codigo, unidadeIdsPermitidas);
    }

    /** Mesmo filtro, restrito ao conjunto de unidades gerenciadas pelo usuário (HU20). */
    public FiltroChamados comUnidadesPermitidas(Collection<UUID> unidadesPermitidas) {
        return new FiltroChamados(status, unidadeId, prioridade, canalOrigem, responsavelId, semResponsavel,
            semPrioridade, codigo, unidadesPermitidas);
    }
}
