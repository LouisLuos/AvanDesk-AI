package com.avandesk.api.chamado.service;

import com.avandesk.api.chamado.dto.AnexoConteudo;
import com.avandesk.api.chamado.dto.AnexoResponse;
import com.avandesk.api.chamado.entity.Anexo;
import com.avandesk.api.chamado.entity.Chamado;
import com.avandesk.api.chamado.entity.Solicitante;
import com.avandesk.api.chamado.entity.StatusChamado;
import com.avandesk.api.chamado.entity.TipoEvento;
import com.avandesk.api.chamado.port.AnexoStoragePort;
import com.avandesk.api.chamado.repository.AnexoRepository;
import com.avandesk.api.chamado.repository.ChamadoRepository;
import com.avandesk.api.core.exception.OperacaoNaoPermitidaException;
import com.avandesk.api.usuario.entity.PerfilUsuario;
import com.avandesk.api.usuario.entity.Usuario;
import com.avandesk.api.usuario.service.UsuarioLogadoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Testes unitários dos casos de uso de anexos, RBAC RN06 e auditoria M12 (HU21 / QA4-06..08).
 */
@ExtendWith(MockitoExtension.class)
class AnexoServiceTest {

    @Mock private AnexoRepository anexoRepository;
    @Mock private ChamadoRepository chamadoRepository;
    @Mock private AnexoStoragePort anexoStoragePort;
    @Mock private EventoHistoricoService eventoHistoricoService;
    @Mock private UsuarioLogadoService usuarioLogadoService;

    @InjectMocks private AnexoService anexoService;

    private static final byte[] PNG_VALIDO = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x01};

    private Usuario analista;
    private Usuario lideranca;
    private Usuario solicitanteAutor;
    private Usuario outroSolicitante;
    private Chamado chamado;

    @BeforeEach
    void setUp() {
        analista = usuario(PerfilUsuario.ANALISTA_SUPORTE, "Analista 01");
        lideranca = usuario(PerfilUsuario.LIDERANCA_TI, "Lideranca TI");
        solicitanteAutor = usuario(PerfilUsuario.SOLICITANTE, "Ana Solicitante");
        outroSolicitante = usuario(PerfilUsuario.SOLICITANTE, "Outro Solicitante");

        Solicitante sol = new Solicitante();
        sol.setId(UUID.randomUUID());
        sol.setUsuario(solicitanteAutor);

        chamado = new Chamado();
        chamado.setId(UUID.randomUUID());
        chamado.setStatus(StatusChamado.EM_ATENDIMENTO);
        chamado.setSolicitante(sol);
        chamado.setCriadoPor(solicitanteAutor);
    }

    @Test
    void deveArmazenarEPersistirAnexoValidoParaAnalista() {
        when(chamadoRepository.findDetalheById(chamado.getId())).thenReturn(Optional.of(chamado));
        when(usuarioLogadoService.obterUsuarioLogado()).thenReturn(analista);
        when(anexoRepository.countByChamadoId(chamado.getId())).thenReturn(0L);
        when(anexoRepository.saveAndFlush(any(Anexo.class))).thenAnswer(inv -> {
            Anexo a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            return a;
        });

        AnexoResponse resp = anexoService.upload(chamado.getId(), "erro_impressora.png", PNG_VALIDO);

        assertEquals("erro_impressora.png", resp.nomeOriginal());
        assertEquals("image/png", resp.mimeType());
        assertEquals(PNG_VALIDO.length, resp.tamanhoBytes());
        verify(anexoStoragePort).armazenar(anyString(), eq(PNG_VALIDO), eq("image/png"));
    }

    @Test
    void deveCompensarRemovendoDoStorageQuandoFalhaAoSalvarNoBanco() {
        when(chamadoRepository.findDetalheById(chamado.getId())).thenReturn(Optional.of(chamado));
        when(usuarioLogadoService.obterUsuarioLogado()).thenReturn(analista);
        when(anexoRepository.countByChamadoId(chamado.getId())).thenReturn(0L);
        doThrow(new RuntimeException("Erro DB")).when(anexoRepository).saveAndFlush(any(Anexo.class));

        assertThrows(RuntimeException.class, () -> anexoService.upload(chamado.getId(), "erro.png", PNG_VALIDO));

        verify(anexoStoragePort).remover(anyString());
    }

    @Test
    void deveBloquearUploadQuandoLimiteDe5AnexosFoiAtingido() {
        when(chamadoRepository.findDetalheById(chamado.getId())).thenReturn(Optional.of(chamado));
        when(usuarioLogadoService.obterUsuarioLogado()).thenReturn(analista);
        when(anexoRepository.countByChamadoId(chamado.getId())).thenReturn(5L);

        assertThrows(OperacaoNaoPermitidaException.class,
            () -> anexoService.upload(chamado.getId(), "sexto.png", PNG_VALIDO));
        verify(anexoStoragePort, never()).armazenar(anyString(), any(), anyString());
    }

    @Test
    @SuppressWarnings("unchecked")
    void qa408AnalistaVisualizaAnexoEGravaEventoImutavelAnexoVisualizado() {
        Anexo anexo = anexoPersistido();
        when(anexoRepository.findDetalheParaAuditoriaById(anexo.getId())).thenReturn(Optional.of(anexo));
        when(usuarioLogadoService.obterUsuarioLogado()).thenReturn(analista);
        when(anexoStoragePort.recuperar(anexo.getChaveStorage())).thenReturn(PNG_VALIDO);

        AnexoConteudo conteudo = anexoService.obterConteudoAuditado(anexo.getId());

        assertArrayEquals(PNG_VALIDO, conteudo.conteudo());
        ArgumentCaptor<Map<String, Object>> dadosCaptor = ArgumentCaptor.forClass(Map.class);
        verify(eventoHistoricoService).registrar(eq(chamado), eq(TipoEvento.ANEXO_VISUALIZADO), eq(analista), dadosCaptor.capture());
        assertEquals(anexo.getId().toString(), dadosCaptor.getValue().get("anexo_id"));
        assertEquals(analista.getNome(), dadosCaptor.getValue().get("visualizado_por_nome"));
    }

    @Test
    void qa408LiderancaTiEOutroSolicitanteRecebem403AoTentarVisualizarAnexo() {
        Anexo anexo = anexoPersistido();
        when(anexoRepository.findDetalheParaAuditoriaById(anexo.getId())).thenReturn(Optional.of(anexo));

        when(usuarioLogadoService.obterUsuarioLogado()).thenReturn(lideranca);
        assertThrows(AccessDeniedException.class, () -> anexoService.obterConteudoAuditado(anexo.getId()));

        when(usuarioLogadoService.obterUsuarioLogado()).thenReturn(outroSolicitante);
        assertThrows(AccessDeniedException.class, () -> anexoService.obterConteudoAuditado(anexo.getId()));

        verify(anexoStoragePort, never()).recuperar(anyString());
        verify(eventoHistoricoService, never()).registrar(any(), any(), any(), any());
    }

    private Anexo anexoPersistido() {
        Anexo a = new Anexo();
        a.setId(UUID.randomUUID());
        a.setChamado(chamado);
        a.setNomeOriginal("evidencia.png");
        a.setChaveStorage("chamados/" + chamado.getId() + "/abc.png");
        a.setMimeType("image/png");
        a.setTamanhoBytes(PNG_VALIDO.length);
        a.setEnviadoPor(analista);
        return a;
    }

    private static Usuario usuario(PerfilUsuario perfil, String nome) {
        Usuario u = new Usuario();
        u.setId(UUID.randomUUID());
        u.setNome(nome);
        u.setPerfil(perfil);
        u.setAtivo(true);
        return u;
    }
}
