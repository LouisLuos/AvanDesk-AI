package com.avandesk.api.chamado.domain;

import com.avandesk.api.core.exception.RegraNegocioException;
import com.avandesk.api.core.exception.TipoArquivoNaoSuportadoException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Testes de domínio de segurança de upload (HU21 / QA4-06 / QA4-07).
 */
class ValidadorAnexoTest {

    @Test
    void deveAceitarFormatosPermitidosComMagicBytesReais() throws IOException {
        byte[] jpg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10};
        byte[] png = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
        byte[] webp = {'R', 'I', 'F', 'F', 0x24, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P', 'V', 'P', '8'};
        byte[] pdf = "%PDF-1.7\n1 0 obj".getBytes(StandardCharsets.US_ASCII);
        byte[] xls = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1, 0x00};
        byte[] xlsx = gerarZip(new String[]{"[Content_Types].xml", "xl/workbook.xml"});

        assertEquals(TipoAnexoPermitido.JPEG, ValidadorAnexo.detectarEValidarTipo("foto.jpg", jpg));
        assertEquals(TipoAnexoPermitido.JPEG, ValidadorAnexo.detectarEValidarTipo("foto.jpeg", jpg));
        assertEquals(TipoAnexoPermitido.PNG, ValidadorAnexo.detectarEValidarTipo("print.png", png));
        assertEquals(TipoAnexoPermitido.WEBP, ValidadorAnexo.detectarEValidarTipo("captura.webp", webp));
        assertEquals(TipoAnexoPermitido.PDF, ValidadorAnexo.detectarEValidarTipo("relatorio.pdf", pdf));
        assertEquals(TipoAnexoPermitido.XLS, ValidadorAnexo.detectarEValidarTipo("planilha.xls", xls));
        assertEquals(TipoAnexoPermitido.XLSX, ValidadorAnexo.detectarEValidarTipo("planilha.xlsx", xlsx));
    }

    @Test
    void qa406DeveRejeitarExecutavelOuScriptDisfarcadoDePngOuXlsx() {
        byte[] exeMz = {0x4D, 0x5A, (byte) 0x90, 0x00, 0x03, 0x00, 0x00, 0x00};
        byte[] scriptSh = "#!/bin/sh\nrm -rf /\n".getBytes(StandardCharsets.UTF_8);

        assertThrows(TipoArquivoNaoSuportadoException.class,
            () -> ValidadorAnexo.detectarEValidarTipo("malware.png", exeMz));
        assertThrows(TipoArquivoNaoSuportadoException.class,
            () -> ValidadorAnexo.detectarEValidarTipo("malware.xlsx", exeMz));
        assertThrows(TipoArquivoNaoSuportadoException.class,
            () -> ValidadorAnexo.detectarEValidarTipo("script.pdf", scriptSh));
    }

    @Test
    void qa406DeveRejeitarZipGenericoRenomeadoParaXlsxEExtensaoDivergente() throws IOException {
        byte[] zipComum = gerarZip(new String[]{"readme.txt", "payload.bin"});
        byte[] png = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

        assertThrows(TipoArquivoNaoSuportadoException.class,
            () -> ValidadorAnexo.detectarEValidarTipo("falsa.xlsx", zipComum));
        assertThrows(TipoArquivoNaoSuportadoException.class,
            () -> ValidadorAnexo.detectarEValidarTipo("png_disfarcado.pdf", png));
    }

    @Test
    void qa407DeveRejeitarArquivoMaiorQue5MbEPathTraversal() {
        byte[] maiorQue5Mb = new byte[(int) ValidadorAnexo.MAX_TAMANHO_BYTES + 1];
        assertThrows(RegraNegocioException.class, () -> ValidadorAnexo.validarTamanho(maiorQue5Mb));

        assertThrows(RegraNegocioException.class, () -> ValidadorAnexo.validarNomeOriginal("../../etc/passwd.png"));
        assertThrows(RegraNegocioException.class, () -> ValidadorAnexo.validarNomeOriginal("..\\windows\\system32.pdf"));
        assertThrows(RegraNegocioException.class, () -> ValidadorAnexo.validarNomeOriginal("subpasta/erro.png"));
    }

    private static byte[] gerarZip(String[] entradas) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            for (String nome : entradas) {
                zos.putNextEntry(new ZipEntry(nome));
                zos.write("<xml/>".getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
            }
        }
        return baos.toByteArray();
    }
}
