package com.avandesk.api.notificacao.service;

import com.avandesk.api.notificacao.config.NotificacaoConfig;
import com.avandesk.api.notificacao.config.NotificacaoEmailProperties;
import com.avandesk.api.notificacao.port.MensagemEmail;
import com.avandesk.api.notificacao.port.NotificacaoPort;
import com.avandesk.api.usuario.service.RecuperacaoSenhaSolicitada;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class EnvioRecuperacaoSenha {

    private static final DateTimeFormatter DATA_E_HORA =
        DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm", MotorDeModelosEmail.PORTUGUES);
    private static final ZoneId FUSO = ZoneId.of("America/Recife");

    private final NotificacaoPort notificacaoPort;
    private final MotorDeModelosEmail motor;
    private final NotificacaoEmailProperties propriedades;

    @Async(NotificacaoConfig.EXECUTOR_DE_NOTIFICACOES)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoSolicitarRecuperacao(RecuperacaoSenhaSolicitada solicitacao) {
        try {
            notificacaoPort.enviar(montar(solicitacao));
        } catch (RuntimeException erro) {
            log.warn("Falha ao enviar o e-mail de recuperação de senha do usuário {}: {}: {}",
                solicitacao.usuarioId(), erro.getClass().getSimpleName(), erro.getMessage());
        }
    }

    MensagemEmail montar(RecuperacaoSenhaSolicitada solicitacao) {
        String link = UriComponentsBuilder.fromUriString(propriedades.urlPortalNormalizada() + "/redefinir-senha")
            .queryParam("token", solicitacao.token())
            .build()
            .toUriString();
        Map<String, Object> variaveis = new HashMap<>();
        variaveis.put("nome", solicitacao.nome());
        variaveis.put("link", link);
        variaveis.put("validoAte", DATA_E_HORA.format(solicitacao.expiraEm().atZone(FUSO)));
        return new MensagemEmail(
            solicitacao.email(),
            "[Nexo] Redefinição de senha",
            motor.processar("email/recuperacao-senha.txt", variaveis),
            motor.processar("email/recuperacao-senha.html", variaveis)
        );
    }
}
