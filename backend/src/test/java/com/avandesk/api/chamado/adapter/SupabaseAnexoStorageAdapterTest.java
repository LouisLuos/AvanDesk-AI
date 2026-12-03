package com.avandesk.api.chamado.adapter;

import com.avandesk.api.chamado.config.StorageProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.RestClient;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ArrayBlockingQueue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SupabaseAnexoStorageAdapterTest {

    private static StorageProperties props(String key) {
        StorageProperties props = new StorageProperties();
        props.setProvider("supabase");
        props.setBucket("chamados-anexos");
        props.setSupabaseUrl("https://projeto.supabase.co/");
        props.setSupabaseServiceRoleKey(key);
        return props;
    }

    @Test
    void deveEnviarAnexoComHeadersCorretosParaBucketSupabase() {
        List<RequisicaoCapturada> objectReqs = new ArrayList<>();
        RestClient.Builder objectBuilder = RestClient.builder()
            .requestFactory(mockFactory(objectReqs, List.of(resposta(HttpStatus.OK, "{\"Key\":\"ok\"}"))));
        RestClient.Builder bucketBuilder = RestClient.builder()
            .requestFactory(mockFactory(new ArrayList<>(), List.of()));

        SupabaseAnexoStorageAdapter adapter = new SupabaseAnexoStorageAdapter(
            props("eyJtoken-jwt"), objectBuilder, bucketBuilder
        );

        adapter.armazenar("chamados/1/foto.png", new byte[]{1, 2, 3}, "image/png");

        assertEquals(1, objectReqs.size());
        RequisicaoCapturada req = objectReqs.getFirst();
        assertEquals(HttpMethod.POST, req.method());
        assertEquals("https://projeto.supabase.co/storage/v1/object/chamados-anexos/chamados/1/foto.png", req.uri().toString());
        assertEquals("eyJtoken-jwt", req.headers().getFirst("apikey"));
        assertEquals("Bearer eyJtoken-jwt", req.headers().getFirst(HttpHeaders.AUTHORIZATION));
        assertEquals("false", req.headers().getFirst("x-upsert"));
    }

    @Test
    void deveCriarBucketPrivadoAutomaticamenteQuandoBucketNaoExistirERetentarUpload() {
        List<RequisicaoCapturada> objectReqs = new ArrayList<>();
        List<RequisicaoCapturada> bucketReqs = new ArrayList<>();

        RestClient.Builder objectBuilder = RestClient.builder()
            .requestFactory(mockFactory(objectReqs, List.of(
                resposta(HttpStatus.NOT_FOUND, "{\"statusCode\":\"404\",\"error\":\"Bucket not found\"}"),
                resposta(HttpStatus.OK, "{\"Key\":\"ok\"}")
            )));
        RestClient.Builder bucketBuilder = RestClient.builder()
            .requestFactory(mockFactory(bucketReqs, List.of(
                resposta(HttpStatus.OK, "{\"name\":\"chamados-anexos\"}")
            )));

        SupabaseAnexoStorageAdapter adapter = new SupabaseAnexoStorageAdapter(
            props("sb_secret_chave123"), objectBuilder, bucketBuilder
        );

        adapter.armazenar("chamados/1/foto.jpg", new byte[]{1, 2, 3}, "image/jpeg");

        assertEquals(2, objectReqs.size());
        assertEquals(1, bucketReqs.size());
        assertEquals("https://projeto.supabase.co/storage/v1/bucket", bucketReqs.getFirst().uri().toString());
        assertEquals("sb_secret_chave123", bucketReqs.getFirst().headers().getFirst("apikey"));
        assertNull(bucketReqs.getFirst().headers().getFirst(HttpHeaders.AUTHORIZATION));
    }

    @Test
    void devePropagarErroDetalhadoQuandoSupabaseRetornarErroDeAutenticacao() {
        List<RequisicaoCapturada> objectReqs = new ArrayList<>();
        RestClient.Builder objectBuilder = RestClient.builder()
            .requestFactory(mockFactory(objectReqs, List.of(
                resposta(HttpStatus.UNAUTHORIZED, "{\"error\":\"Invalid JWT\"}")
            )));
        RestClient.Builder bucketBuilder = RestClient.builder()
            .requestFactory(mockFactory(new ArrayList<>(), List.of()));

        SupabaseAnexoStorageAdapter adapter = new SupabaseAnexoStorageAdapter(
            props("chave-invalida"), objectBuilder, bucketBuilder
        );

        IllegalStateException ex = assertThrows(IllegalStateException.class,
            () -> adapter.armazenar("chamados/1/foto.png", new byte[]{1, 2, 3}, "image/png"));
        assertTrue(ex.getMessage().contains("401"));
        assertTrue(ex.getMessage().contains("Invalid JWT"));
    }

    private record RequisicaoCapturada(HttpMethod method, URI uri, HttpHeaders headers) {}

    private static ClientHttpResponse resposta(HttpStatus status, String body) {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        return new ClientHttpResponse() {
            @Override public HttpStatus getStatusCode() { return status; }
            @Override public String getStatusText() { return status.getReasonPhrase(); }
            @Override public void close() {}
            @Override public InputStream getBody() { return new ByteArrayInputStream(bytes); }
            @Override public HttpHeaders getHeaders() {
                HttpHeaders h = new HttpHeaders();
                h.setContentType(MediaType.APPLICATION_JSON);
                return h;
            }
        };
    }

    private static ClientHttpRequestFactory mockFactory(List<RequisicaoCapturada> capturadas, List<ClientHttpResponse> respostas) {
        Queue<ClientHttpResponse> fila = new ArrayBlockingQueue<>(Math.max(1, respostas.size()));
        fila.addAll(respostas);
        return (URI uri, HttpMethod httpMethod) -> {
            HttpHeaders headers = new HttpHeaders();
            Map<String, Object> attributes = new HashMap<>();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            return new ClientHttpRequest() {
                @Override public HttpMethod getMethod() { return httpMethod; }
                @Override public URI getURI() { return uri; }
                @Override public HttpHeaders getHeaders() { return headers; }
                @Override public Map<String, Object> getAttributes() { return attributes; }
                @Override public OutputStream getBody() { return out; }
                @Override public ClientHttpResponse execute() {
                    HttpHeaders snapshot = new HttpHeaders();
                    snapshot.putAll(headers);
                    capturadas.add(new RequisicaoCapturada(httpMethod, uri, snapshot));
                    return fila.remove();
                }
            };
        };
    }
}
