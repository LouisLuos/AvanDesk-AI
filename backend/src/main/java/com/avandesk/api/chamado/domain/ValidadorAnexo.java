package com.avandesk.api.chamado.domain;

import com.avandesk.api.core.exception.RegraNegocioException;
import com.avandesk.api.core.exception.TipoArquivoNaoSuportadoException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Regras puras de domínio para validação de segurança de anexos (HU21 / RN01):
 * - Tamanho máximo (5 MB) e limite por chamado (5 anexos)
 * - Proteção contra Path Traversal no nome original
 * - Validação binária real (Magic Bytes) para JPG, PNG, WebP, PDF, XLSX e XLS
 * - Cálculo de integridade SHA-256 e geração de chave isolada de storage
 */
public final class ValidadorAnexo {

    public static final long MAX_TAMANHO_BYTES = 5L * 1024L * 1024L;
    public static final int MAX_ANEXOS_POR_CHAMADO = 5;

    private static final byte[] MAGIC_PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
    private static final byte[] MAGIC_PDF = {0x25, 0x50, 0x44, 0x46, 0x2D}; // %PDF-
    private static final byte[] MAGIC_OLE2 = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1};
    private static final byte[] MAGIC_ZIP = {0x50, 0x4B, 0x03, 0x04}; // PK..

    private ValidadorAnexo() {
    }

    public static String validarNomeOriginal(String nomeOriginal) {
        if (nomeOriginal == null || nomeOriginal.isBlank()) {
            throw new RegraNegocioException("O nome do arquivo é obrigatório.");
        }
        String limpo = nomeOriginal.trim();
        if (limpo.contains("..") || limpo.contains("/") || limpo.contains("\\") || limpo.indexOf('\0') >= 0) {
            throw new RegraNegocioException("Nome de arquivo inválido: caracteres de caminho (path traversal) não são permitidos.");
        }
        for (int i = 0; i < limpo.length(); i++) {
            if (Character.isISOControl(limpo.charAt(i))) {
                throw new RegraNegocioException("Nome de arquivo inválido: contém caracteres de controle não permitidos.");
            }
        }
        if (limpo.length() > 255) {
            throw new RegraNegocioException("Nome de arquivo excede o limite de 255 caracteres.");
        }
        return limpo;
    }

    public static void validarTamanho(byte[] conteudo) {
        if (conteudo == null || conteudo.length == 0) {
            throw new RegraNegocioException("O arquivo enviado está vazio.");
        }
        if (conteudo.length > MAX_TAMANHO_BYTES) {
            throw new RegraNegocioException("O arquivo excede o tamanho máximo permitido de 5 MB.");
        }
    }

    public static TipoAnexoPermitido detectarEValidarTipo(String nomeOriginal, byte[] conteudo) {
        String extensao = extrairExtensao(nomeOriginal);
        TipoAnexoPermitido detectado = detectarPorMagicBytes(conteudo);
        if (detectado == null) {
            throw new TipoArquivoNaoSuportadoException(
                "Tipo de arquivo não suportado ou assinatura binária inválida. Envie apenas JPG, PNG, WebP, PDF, XLSX ou XLS.");
        }
        if (extensao == null || !detectado.aceitaExtensao(extensao)) {
            throw new TipoArquivoNaoSuportadoException(
                "A extensão do arquivo não corresponde ao conteúdo binário real (%s)."
                    .formatted(detectado.getMimeType()));
        }
        return detectado;
    }

    public static String calcularSha256(byte[] conteudo) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(conteudo));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Algoritmo SHA-256 indisponível na JVM.", ex);
        }
    }

    public static String gerarChaveStorage(UUID chamadoId, TipoAnexoPermitido tipo) {
        return "chamados/%s/%s.%s".formatted(chamadoId, UUID.randomUUID(), tipo.getExtensaoPadrao());
    }

    private static String extrairExtensao(String nomeOriginal) {
        int ponto = nomeOriginal.lastIndexOf('.');
        if (ponto < 0 || ponto == nomeOriginal.length() - 1) {
            return null;
        }
        return nomeOriginal.substring(ponto + 1).toLowerCase(Locale.ROOT);
    }

    private static TipoAnexoPermitido detectarPorMagicBytes(byte[] bytes) {
        if (bytes.length < 4) {
            return null;
        }
        // JPEG: FF D8 FF
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return TipoAnexoPermitido.JPEG;
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (comecaCom(bytes, MAGIC_PNG)) {
            return TipoAnexoPermitido.PNG;
        }
        // WebP: RIFF....WEBP
        if (bytes.length >= 12
            && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
            && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return TipoAnexoPermitido.WEBP;
        }
        // PDF: %PDF-
        if (comecaCom(bytes, MAGIC_PDF)) {
            return TipoAnexoPermitido.PDF;
        }
        // XLS (OLE2 Compound Binary): D0 CF 11 E0 A1 B1 1A E1
        if (comecaCom(bytes, MAGIC_OLE2)) {
            return TipoAnexoPermitido.XLS;
        }
        // XLSX (OOXML ZIP container contendo [Content_Types].xml e xl/)
        if (comecaCom(bytes, MAGIC_ZIP) && ehPlanilhaXlsx(bytes)) {
            return TipoAnexoPermitido.XLSX;
        }
        return null;
    }

    private static boolean comecaCom(byte[] bytes, byte[] prefixo) {
        if (bytes.length < prefixo.length) {
            return false;
        }
        for (int i = 0; i < prefixo.length; i++) {
            if (bytes[i] != prefixo[i]) {
                return false;
            }
        }
        return true;
    }

    private static boolean ehPlanilhaXlsx(byte[] bytes) {
        boolean temContentTypes = false;
        boolean temPastaXl = false;
        int entradasLidas = 0;
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null && entradasLidas < 200) {
                entradasLidas++;
                String nome = entry.getName();
                if ("[Content_Types].xml".equals(nome)) {
                    temContentTypes = true;
                } else if (nome.startsWith("xl/")) {
                    temPastaXl = true;
                }
                if (temContentTypes && temPastaXl) {
                    return true;
                }
            }
        } catch (IOException | IllegalArgumentException ex) {
            return false;
        }
        return false;
    }
}
