package com.avandesk.api.chamado.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Propriedades de configuração do serviço de storage de anexos (HU21).
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "nexo.storage")
public class StorageProperties {

    /** Provedor ativo: "supabase" (produção) ou "local" (dev/testes). */
    private String provider = "local";

    /** Nome do bucket privado no Supabase Storage. */
    private String bucket = "chamados-anexos";

    /** URL base do projeto Supabase (ex.: https://xxxx.supabase.co). */
    private String supabaseUrl = "";

    /** Chave Service Role do Supabase para acesso server-side ao bucket privado. */
    private String supabaseServiceRoleKey = "";

    /** Diretório local usado pelo adaptador "local" em dev/CI. */
    private String localDir = System.getProperty("java.io.tmpdir") + "/nexo-anexos";
}
