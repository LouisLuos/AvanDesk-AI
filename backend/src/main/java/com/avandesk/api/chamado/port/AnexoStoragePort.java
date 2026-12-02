package com.avandesk.api.chamado.port;

/**
 * Porta de saída (Hexagonal / DIP) para persistência binária de anexos de chamados (HU21 / T21.2).
 * Desacopla o caso de uso do provedor concreto (Supabase Storage, S3 ou disco local).
 */
public interface AnexoStoragePort {

    void armazenar(String chaveStorage, byte[] conteudo, String mimeType);

    byte[] recuperar(String chaveStorage);

    void remover(String chaveStorage);
}
