package com.avandesk.api.notificacao.config;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "nexo.notificacoes.email")
public record NotificacaoEmailProperties(

    boolean habilitado,

    @NotBlank
    @Email
    String remetente,

    String urlPortal
) {

    @ConstructorBinding
    public NotificacaoEmailProperties {
    }

    public NotificacaoEmailProperties(boolean habilitado, String remetente) {
        this(habilitado, remetente, "http://localhost:4200");
    }

    public String urlPortalNormalizada() {
        String base = (urlPortal == null || urlPortal.isBlank()) ? "http://localhost:4200" : urlPortal.trim();
        return base.replaceAll("/+$", "");
    }
}
