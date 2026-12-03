package com.avandesk.api.chamado.adapter;

import com.avandesk.api.chamado.config.StorageProperties;
import com.avandesk.api.chamado.port.AnexoStoragePort;
import com.avandesk.api.core.exception.RecursoNaoEncontradoException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;

/**
 * Adaptador de infraestrutura (Ports & Adapters) para persistir anexos em bucket privado
 * do Supabase Storage via REST API v1, mantendo o domínio 100% desacoplado do provedor.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "nexo.storage.provider", havingValue = "supabase")
public class SupabaseAnexoStorageAdapter implements AnexoStoragePort {

    private final RestClient objectClient;
    private final RestClient bucketClient;
    private final String bucket;

    @Autowired
    public SupabaseAnexoStorageAdapter(StorageProperties properties) {
        this(properties, RestClient.builder(), RestClient.builder());
    }

    SupabaseAnexoStorageAdapter(
        StorageProperties properties,
        RestClient.Builder objectClientBuilder,
        RestClient.Builder bucketClientBuilder
    ) {
        String baseUrl = normalizarBaseUrl(properties.getSupabaseUrl());
        String serviceRoleKey = normalizarChave(properties.getSupabaseServiceRoleKey());
        if (baseUrl.isBlank() || serviceRoleKey.isBlank()) {
            throw new IllegalStateException(
                "nexo.storage.provider=supabase exige SUPABASE_URL e SUPABASE_SERVICE_ROLE_KEY configurados.");
        }
        this.bucket = properties.getBucket() == null || properties.getBucket().isBlank()
            ? "chamados-anexos"
            : properties.getBucket().trim();
        this.objectClient = configurarBuilder(objectClientBuilder, baseUrl + "/storage/v1/object", serviceRoleKey).build();
        this.bucketClient = configurarBuilder(bucketClientBuilder, baseUrl + "/storage/v1/bucket", serviceRoleKey).build();
    }

    @Override
    public void armazenar(String chaveStorage, byte[] conteudo, String mimeType) {
        String caminho = montarCaminho(chaveStorage);
        try {
            enviarObjeto(caminho, conteudo, mimeType);
        } catch (RestClientResponseException ex) {
            if (ehErroBucketInexistente(ex)) {
                log.warn("Bucket '{}' não encontrado no Supabase Storage. Criando bucket privado automaticamente...", bucket);
                criarBucketPrivado();
                try {
                    enviarObjeto(caminho, conteudo, mimeType);
                    return;
                } catch (RestClientResponseException retryEx) {
                    registrarEPropagarErro(chaveStorage, retryEx);
                }
            }
            registrarEPropagarErro(chaveStorage, ex);
        } catch (RestClientException ex) {
            log.error("Erro de comunicação ao enviar anexo '{}' para o Supabase Storage: {}", chaveStorage, ex.getMessage());
            throw new IllegalStateException("Falha de comunicação com o Supabase Storage: " + ex.getMessage(), ex);
        }
    }

    @Override
    public byte[] recuperar(String chaveStorage) {
        String caminho = montarCaminho(chaveStorage);
        try {
            byte[] bytes = objectClient.get()
                .uri(caminho)
                .retrieve()
                .body(byte[].class);
            if (bytes == null) {
                throw new RecursoNaoEncontradoException("Conteúdo do anexo não encontrado no storage.");
            }
            return bytes;
        } catch (HttpClientErrorException.NotFound ex) {
            throw new RecursoNaoEncontradoException("Conteúdo do anexo não encontrado no storage.");
        } catch (RestClientResponseException ex) {
            log.error(
                "Erro ao recuperar anexo '{}' do bucket '{}' no Supabase Storage (HTTP {}): {}",
                chaveStorage, bucket, ex.getStatusCode().value(), ex.getResponseBodyAsString()
            );
            throw new IllegalStateException(
                "Falha ao recuperar anexo no Supabase Storage (HTTP %d): %s"
                    .formatted(ex.getStatusCode().value(), ex.getResponseBodyAsString()),
                ex
            );
        }
    }

    @Override
    public void remover(String chaveStorage) {
        String caminho = montarCaminho(chaveStorage);
        try {
            objectClient.delete()
                .uri(caminho)
                .retrieve()
                .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Falha ao remover objeto {} do Supabase Storage durante compensação: {}", chaveStorage, ex.getMessage());
        }
    }

    private void enviarObjeto(String caminho, byte[] conteudo, String mimeType) {
        objectClient.post()
            .uri(caminho)
            .contentType(MediaType.parseMediaType(mimeType))
            .header("x-upsert", "false")
            .body(conteudo)
            .retrieve()
            .toBodilessEntity();
    }

    private void criarBucketPrivado() {
        try {
            bucketClient.post()
                .uri("")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("id", bucket, "name", bucket, "public", false))
                .retrieve()
                .toBodilessEntity();
            log.info("Bucket privado '{}' criado com sucesso no Supabase Storage.", bucket);
        } catch (RestClientResponseException ex) {
            // 409 Conflict indica que outra requisição criou o bucket simultaneamente
            if (ex.getStatusCode().value() == 409) {
                return;
            }
            log.error(
                "Não foi possível criar o bucket '{}' no Supabase Storage (HTTP {}): {}",
                bucket, ex.getStatusCode().value(), ex.getResponseBodyAsString()
            );
            throw new IllegalStateException(
                "Bucket '%s' não encontrado e falhou ao ser criado no Supabase Storage (HTTP %d): %s"
                    .formatted(bucket, ex.getStatusCode().value(), ex.getResponseBodyAsString()),
                ex
            );
        }
    }

    private boolean ehErroBucketInexistente(RestClientResponseException ex) {
        int status = ex.getStatusCode().value();
        String body = ex.getResponseBodyAsString();
        return (status == 404 || status == 400)
            && body != null
            && body.toLowerCase().contains("bucket not found");
    }

    private void registrarEPropagarErro(String chaveStorage, RestClientResponseException ex) {
        log.error(
            "Erro ao enviar anexo '{}' para o bucket '{}' no Supabase Storage (HTTP {}): {}",
            chaveStorage, bucket, ex.getStatusCode().value(), ex.getResponseBodyAsString()
        );
        throw new IllegalStateException(
            "Falha ao armazenar anexo no Supabase Storage (HTTP %d): %s"
                .formatted(ex.getStatusCode().value(), ex.getResponseBodyAsString()),
            ex
        );
    }

    private RestClient.Builder configurarBuilder(RestClient.Builder builder, String baseUrl, String serviceRoleKey) {
        builder.baseUrl(baseUrl).defaultHeader("apikey", serviceRoleKey);
        if (!serviceRoleKey.startsWith("sb_secret_")) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + serviceRoleKey);
        }
        return builder;
    }

    private static String normalizarBaseUrl(String url) {
        if (url == null) {
            return "";
        }
        return url.trim()
            .replaceAll("/+$", "")
            .replaceAll("/storage/v1$", "");
    }

    private static String normalizarChave(String chave) {
        if (chave == null) {
            return "";
        }
        return chave.trim().replaceAll("^\"|\"$", "");
    }

    private String montarCaminho(String chaveStorage) {
        String limpa = chaveStorage.replaceAll("^/+", "");
        return "/%s/%s".formatted(bucket, limpa);
    }
}
