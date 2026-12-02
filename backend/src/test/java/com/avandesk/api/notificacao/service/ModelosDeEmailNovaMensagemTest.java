package com.avandesk.api.notificacao.service;

import com.avandesk.api.catalogo.entity.Categoria;
import com.avandesk.api.chamado.entity.Chamado;
import com.avandesk.api.chamado.entity.OrigemDado;
import com.avandesk.api.chamado.entity.Solicitante;
import com.avandesk.api.chamado.entity.StatusChamado;
import com.avandesk.api.notificacao.config.NotificacaoEmailProperties;
import com.avandesk.api.notificacao.entity.NotificacaoEmail;
import com.avandesk.api.notificacao.port.MensagemEmail;
import com.avandesk.api.unidade.entity.Unidade;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ModelosDeEmailNovaMensagemTest {

    @Test
    void deveGerarEmailDeNovaMensagemComDeepLinkParaOPortalDoSolicitante() {
        ModelosDeEmail modelos = new ModelosDeEmail(
            new MotorDeModelosEmail(),
            new NotificacaoEmailProperties(true, "nao-responda@lumen.local", "https://nexo.lumen.local/")
        );

        Unidade unidade = new Unidade();
        unidade.setNome("U.01 Centro");
        Categoria categoria = new Categoria();
        categoria.setNome("Rede");
        Solicitante solicitante = new Solicitante();
        solicitante.setNome("Ana Ribeiro");
        solicitante.setEmail("ana.ribeiro@lumen.local");

        UUID chamadoId = UUID.randomUUID();
        Chamado chamado = new Chamado();
        chamado.setId(chamadoId);
        chamado.setCodigo("LUM-2026-000777");
        chamado.setUnidade(unidade);
        chamado.setCategoria(categoria);
        chamado.setSolicitante(solicitante);
        chamado.setStatus(StatusChamado.EM_ATENDIMENTO);
        chamado.setAbertoEm(Instant.now());
        chamado.setOrigemDado(OrigemDado.TESTE);

        NotificacaoEmail notif = NotificacaoEmail.deNovaMensagem(chamado, Instant.now(), Instant.now().plusSeconds(120));
        MensagemEmail email = modelos.montar(notif);

        String esperado = "https://nexo.lumen.local/solicitante/chamados/" + chamadoId;
        assertTrue(email.assunto().contains("LUM-2026-000777"));
        assertTrue(email.texto().contains(esperado));
        assertTrue(email.html().contains(esperado));
    }
}
