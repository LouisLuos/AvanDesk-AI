package com.avandesk.api.chamado.adapter;

import com.avandesk.api.chamado.config.StorageProperties;
import com.avandesk.api.chamado.port.AnexoStoragePort;
import com.avandesk.api.core.exception.RecursoNaoEncontradoException;
import com.avandesk.api.core.exception.RegraNegocioException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Adaptador local de storage usado em desenvolvimento e testes automatizados (CI)
 * quando nexo.storage.provider=local. Protege contra Path Traversal via normalização estrita.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "nexo.storage.provider", havingValue = "local", matchIfMissing = true)
public class LocalAnexoStorageAdapter implements AnexoStoragePort {

    private final Path diretorioBase;

    public LocalAnexoStorageAdapter(StorageProperties properties) {
        this.diretorioBase = Path.of(properties.getLocalDir()).toAbsolutePath().normalize();
    }

    @Override
    public void armazenar(String chaveStorage, byte[] conteudo, String mimeType) {
        Path destino = resolverCaminhoSeguro(chaveStorage);
        try {
            Files.createDirectories(destino.getParent());
            Files.write(destino, conteudo);
        } catch (IOException ex) {
            throw new IllegalStateException("Não foi possível gravar o anexo no storage local.", ex);
        }
    }

    @Override
    public byte[] recuperar(String chaveStorage) {
        Path origem = resolverCaminhoSeguro(chaveStorage);
        if (!Files.exists(origem)) {
            throw new RecursoNaoEncontradoException("Conteúdo do anexo não encontrado no storage.");
        }
        try {
            return Files.readAllBytes(origem);
        } catch (IOException ex) {
            throw new IllegalStateException("Não foi possível ler o anexo do storage local.", ex);
        }
    }

    @Override
    public void remover(String chaveStorage) {
        Path destino = resolverCaminhoSeguro(chaveStorage);
        try {
            Files.deleteIfExists(destino);
        } catch (IOException ex) {
            log.warn("Falha ao remover arquivo {} do storage local: {}", chaveStorage, ex.getMessage());
        }
    }

    private Path resolverCaminhoSeguro(String chaveStorage) {
        Path resolvido = diretorioBase.resolve(chaveStorage).normalize();
        if (!resolvido.startsWith(diretorioBase)) {
            throw new RegraNegocioException("Chave de storage inválida (tentativa de path traversal).");
        }
        return resolvido;
    }
}
