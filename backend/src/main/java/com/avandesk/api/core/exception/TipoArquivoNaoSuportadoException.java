package com.avandesk.api.core.exception;

/**
 * Exceção lançada quando um arquivo enviado não corresponde aos tipos MIME
 * e assinaturas binárias (Magic Bytes) permitidos pela política de segurança (HU21 / RN01).
 * Mapeada para HTTP 415 Unsupported Media Type no GlobalExceptionHandler.
 */
public class TipoArquivoNaoSuportadoException extends RuntimeException {
    public TipoArquivoNaoSuportadoException(String mensagem) {
        super(mensagem);
    }
}
