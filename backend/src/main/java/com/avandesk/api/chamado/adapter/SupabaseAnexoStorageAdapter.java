package com.avandesk.api.chamado.adapter;

import com.avandesk.api.chamado.config.StorageProperties;
import com.avandesk.api.chamado.port.AnexoStoragePort;
import com.avandesk.api.core.exception.RecursoNaoEncontradoException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Adaptador de infraestrutura (Ports & Adapters) para persistir anexos em bucket privado
 * do Supabase Storage via REST API v1, mantendo o domínio 100% desacoplado do provedor.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "nexo.storage.provider", havingValue = "supabase")
public class SupabaseAnexoStorageAdapter implements AnexoStoragePort {

    private final RestClient restClient;
    private final String bucket;

    public SupabaseAnexoStorageAdapter(StorageProperties properties) {
        String baseUrl = properties.getSupabaseUrl() == null ? "" : properties.getSupabaseUrl().replaceAll("/+$", "");
        String serviceRoleKey = properties.getSupabaseServiceRoleKey() == null ? "" : properties.getSupabaseServiceRoleKey().trim();
        if (baseUrl.isBlank() || serviceRoleKey.isBlank()) {
            throw new IllegalStateException(
                "nexo.storage.provider=supabase exige SUPABASE_URL e SUPABASE_SERVICE_ROLE_KEY configurados.");
        }
        this.bucket = properties.getBucket();
        RestClient.Builder builder = RestClient.builder()
            .baseUrl(baseUrl + "/storage/v1/object")
            .defaultHeader("apikey", serviceRoleKey);
        if (!serviceRoleKey.startsWith("sb_secret_")) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + serviceRoleKey);
        }
        this.restClient = builder.build();
    }

    @Override
    public void armazenar(String chaveStorage, byte[] conteudo, String mimeType) {
        String caminho = montarCaminho(chaveStorage);
        restClient.post()
            .uri(caminho)
            .contentType(MediaType.parseMediaType(mimeType))
            .header("x-upsert", "false")
            .body(conteudo)
            .retrieve()
            .toBodilessEntity();
    }

    @Override
    public byte[] recuperar(String chaveStorage) {
        String caminho = montarCaminho(chaveStorage);
        try {
            byte[] bytes = restClient.get()
                .uri(caminho)
                .retrieve()
                .body(byte[].class);
            if (bytes == null) {
                throw new RecursoNaoEncontradoException("Conteúdo do anexo não encontrado no storage.");
            }
            return bytes;
        } catch (HttpClientErrorException.NotFound ex) {
            throw new RecursoNaoEncontradoException("Conteúdo do anexo não encontrado no storage.");
        }
    }

    @Override
    public void remover(String chaveStorage) {
        String caminho = montarCaminho(chaveStorage);
        try {
            restClient.delete()
                .uri(caminho)
                .retrieve()
                .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Falha ao remover objeto {} do Supabase Storage durante compensação: {}", chaveStorage, ex.getMessage());
        }
    }

    private String montarCaminho(String chaveStorage) {
        String limpa = chaveStorage.replaceAll("^/+", "");
        return "/%s/%s".formatted(bucket, limpa);
    }
}
