package com.avandesk.api.chamado.service;

import com.avandesk.api.chamado.entity.Chamado;

import java.util.UUID;

/**
 * Evento interno publicado quando um analista envia mensagem pública na thread do chamado,
 * disparando notificação por e-mail com deep link para o solicitante (HU18 / T18.2).
 */
public record MensagemPublicaEnviadaAoSolicitante(
    Chamado chamado,
    UUID registroContatoId
) {
}
