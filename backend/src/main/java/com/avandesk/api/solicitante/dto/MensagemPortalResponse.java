package com.avandesk.api.solicitante.dto;

import com.avandesk.api.chamado.entity.CanalOrigem;
import com.avandesk.api.chamado.entity.DirecaoContato;
import com.avandesk.api.chamado.entity.RegistroContato;

import java.time.Instant;
import java.util.UUID;

/**
 * Mensagem pública da thread do chamado no Portal do Solicitante (HU18).
 * Notas internas da TI jamais são mapeadas para este DTO.
 */
public record MensagemPortalResponse(
    UUID id,
    CanalOrigem canal,
    DirecaoContato direcao,
    String conteudo,
    Instant ocorridoEm,
    String autorNome
) {
    public static MensagemPortalResponse de(RegistroContato contato) {
        String autor;
        if (contato.getDirecao() == DirecaoContato.RECEBIDO) {
            autor = contato.getSolicitante() != null && contato.getSolicitante().getNome() != null
                ? contato.getSolicitante().getNome()
                : "Você";
        } else {
            autor = contato.getRegistradoPor() != null
                ? contato.getRegistradoPor().getNome()
                : "Equipe de Suporte";
        }
        return new MensagemPortalResponse(
            contato.getId(),
            contato.getCanal(),
            contato.getDirecao(),
            contato.getConteudo(),
            contato.getOcorridoEm(),
            autor
        );
    }
}
