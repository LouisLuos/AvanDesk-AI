package com.avandesk.api.solicitante.service;

import com.avandesk.api.catalogo.entity.Categoria;
import com.avandesk.api.catalogo.repository.CategoriaRepository;
import com.avandesk.api.catalogo.repository.SistemaEquipamentoRepository;
import com.avandesk.api.chamado.entity.CanalOrigem;
import com.avandesk.api.chamado.entity.Chamado;
import com.avandesk.api.chamado.entity.DirecaoContato;
import com.avandesk.api.chamado.entity.MotivoEspera;
import com.avandesk.api.chamado.entity.OrigemDado;
import com.avandesk.api.chamado.entity.RegistroContato;
import com.avandesk.api.chamado.entity.Solicitante;
import com.avandesk.api.chamado.entity.StatusChamado;
import com.avandesk.api.chamado.entity.TipoEvento;
import com.avandesk.api.chamado.repository.ChamadoRepository;
import com.avandesk.api.chamado.repository.EventoHistoricoRepository;
import com.avandesk.api.chamado.repository.RegistroContatoRepository;
import com.avandesk.api.chamado.repository.SolicitanteRepository;
import com.avandesk.api.chamado.service.ChamadoService;
import com.avandesk.api.chamado.service.EventoHistoricoService;
import com.avandesk.api.core.exception.OperacaoNaoPermitidaException;
import com.avandesk.api.core.exception.RecursoNaoEncontradoException;
import com.avandesk.api.solicitante.dto.MensagemPortalRequest;
import com.avandesk.api.solicitante.dto.MensagemPortalResponse;
import com.avandesk.api.solicitante.dto.SolicitanteChamadoDetalheResponse;
import com.avandesk.api.unidade.entity.Unidade;
import com.avandesk.api.unidade.repository.UnidadeRepository;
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

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Testes de segurança (IDOR, separação de notas internas) e regras de domínio do Portal (HU18 / T18.4).
 */
@ExtendWith(MockitoExtension.class)
class SolicitanteChamadoServiceTest {

    @Mock private ChamadoRepository chamadoRepository;
    @Mock private SolicitanteRepository solicitanteRepository;
    @Mock private RegistroContatoRepository registroContatoRepository;
    @Mock private EventoHistoricoRepository eventoHistoricoRepository;
    @Mock private EventoHistoricoService eventoHistoricoService;
    @Mock private ChamadoService chamadoService;
    @Mock private UsuarioLogadoService usuarioLogadoService;
    @Mock private UnidadeRepository unidadeRepository;
    @Mock private CategoriaRepository categoriaRepository;
    @Mock private SistemaEquipamentoRepository sistemaEquipamentoRepository;

    @InjectMocks
    private SolicitanteChamadoService service;

    private Usuario usuarioAna;
    private Solicitante solicitanteAna;
    private Chamado chamadoAna;

    @BeforeEach
    void setUp() {
        usuarioAna = new Usuario();
        usuarioAna.setId(UUID.randomUUID());
        usuarioAna.setNome("Ana Ribeiro");
        usuarioAna.setEmail("ana.ribeiro@lumen.local");
        usuarioAna.setPerfil(PerfilUsuario.SOLICITANTE);

        solicitanteAna = new Solicitante();
        solicitanteAna.setId(UUID.randomUUID());
        solicitanteAna.setNome("Ana Ribeiro");
        solicitanteAna.setEmail("ana.ribeiro@lumen.local");
        solicitanteAna.setUsuario(usuarioAna);

        Unidade unidade = new Unidade();
        unidade.setId(UUID.randomUUID());
        unidade.setNome("U.01 Centro");

        Categoria categoria = new Categoria();
        categoria.setId(UUID.randomUUID());
        categoria.setNome("Impressoras");

        chamadoAna = new Chamado();
        chamadoAna.setId(UUID.randomUUID());
        chamadoAna.setCodigo("LUM-2026-000900");
        chamadoAna.setUnidade(unidade);
        chamadoAna.setCategoria(categoria);
        chamadoAna.setSolicitante(solicitanteAna);
        chamadoAna.setCanalOrigem(CanalOrigem.PORTAL);
        chamadoAna.setDescricao("Impressora da recepção não imprime etiquetas.");
        chamadoAna.setStatus(StatusChamado.EM_ATENDIMENTO);
        chamadoAna.setAbertoEm(Instant.now().minus(1, ChronoUnit.HOURS));
        chamadoAna.setOrigemDado(OrigemDado.TESTE);

        lenient().when(usuarioLogadoService.obterUsuarioLogado()).thenReturn(usuarioAna);
        lenient().when(solicitanteRepository.findByUsuarioId(usuarioAna.getId())).thenReturn(Optional.of(solicitanteAna));
    }

    @Test
    void t184AntiIdorDeveRetornar404AoAcessarOuComentarChamadoDeOutroSolicitante() {
        UUID chamadoDeOutro = UUID.randomUUID();
        when(chamadoRepository.findDetalheByIdAndSolicitanteId(chamadoDeOutro, solicitanteAna.getId()))
            .thenReturn(Optional.empty());

        assertThrows(RecursoNaoEncontradoException.class, () -> service.detalharMeuChamado(chamadoDeOutro));
        assertThrows(RecursoNaoEncontradoException.class, () -> service.listarMensagens(chamadoDeOutro));
        assertThrows(RecursoNaoEncontradoException.class,
            () -> service.enviarMensagem(chamadoDeOutro, new MensagemPortalRequest("Tentando invadir")));
        assertThrows(RecursoNaoEncontradoException.class, () -> service.confirmarResolucao(chamadoDeOutro));

        verify(registroContatoRepository, never()).save(any());
        verify(eventoHistoricoService, never()).registrar(any(), any(), any(), any());
    }

    @Test
    void t184DeveConsultarApenasMensagensPublicasOcultandoNotasInternas() {
        RegistroContato publica = new RegistroContato();
        publica.setId(UUID.randomUUID());
        publica.setChamado(chamadoAna);
        publica.setSolicitante(solicitanteAna);
        publica.setCanal(CanalOrigem.PORTAL);
        publica.setDirecao(DirecaoContato.ENVIADO);
        publica.setConteudo("Já reiniciei o spooler de impressão, pode testar?");
        publica.setOcorridoEm(Instant.now());
        publica.setInterna(false);

        when(chamadoRepository.findDetalheByIdAndSolicitanteId(chamadoAna.getId(), solicitanteAna.getId()))
            .thenReturn(Optional.of(chamadoAna));
        when(registroContatoRepository.findByChamadoIdAndInternaFalseOrderByOcorridoEmAsc(chamadoAna.getId()))
            .thenReturn(List.of(publica));

        List<MensagemPortalResponse> mensagens = service.listarMensagens(chamadoAna.getId());

        assertEquals(1, mensagens.size());
        assertEquals("Já reiniciei o spooler de impressão, pode testar?", mensagens.getFirst().conteudo());
        verify(registroContatoRepository).findByChamadoIdAndInternaFalseOrderByOcorridoEmAsc(chamadoAna.getId());
        verify(registroContatoRepository, never()).findByChamadoIdOrderByOcorridoEmAsc(any());
    }

    @Test
    void t182DeveDestravarAguardandoSolicitanteParaEmAtendimentoERegistrarRetornoRecebido() {
        chamadoAna.setStatus(StatusChamado.AGUARDANDO);
        chamadoAna.setMotivoEspera(MotivoEspera.SOLICITANTE);
        chamadoAna.setEsperaIniciadaEm(Instant.now().minus(10, ChronoUnit.MINUTES));

        when(chamadoRepository.findDetalheByIdAndSolicitanteId(chamadoAna.getId(), solicitanteAna.getId()))
            .thenReturn(Optional.of(chamadoAna));
        when(registroContatoRepository.save(any(RegistroContato.class))).thenAnswer(inv -> {
            RegistroContato rc = inv.getArgument(0);
            rc.setId(UUID.randomUUID());
            return rc;
        });

        SolicitanteChamadoDetalheResponse resp = service.enviarMensagem(
            chamadoAna.getId(), new MensagemPortalRequest("Testei novamente e continua piscando em vermelho."));

        assertEquals(StatusChamado.EM_ATENDIMENTO, resp.status());
        assertNull(resp.motivoEspera());
        assertNull(chamadoAna.getEsperaIniciadaEm());

        ArgumentCaptor<RegistroContato> contatoCaptor = ArgumentCaptor.forClass(RegistroContato.class);
        verify(registroContatoRepository).save(contatoCaptor.capture());
        assertEquals(CanalOrigem.PORTAL, contatoCaptor.getValue().getCanal());
        assertEquals(DirecaoContato.RECEBIDO, contatoCaptor.getValue().getDirecao());
        assertFalse(contatoCaptor.getValue().isInterna());

        verify(eventoHistoricoService).registrar(eq(chamadoAna), eq(TipoEvento.REGISTRO_DE_CONTATO_RECEBIDO), eq(usuarioAna), any());
        verify(eventoHistoricoService).registrar(eq(chamadoAna), eq(TipoEvento.RETORNO_RECEBIDO), eq(usuarioAna), any());
    }

    @Test
    void t182DeveReabrirChamadoResolvidoDentroDe7DiasAoResponderNaThread() {
        chamadoAna.setStatus(StatusChamado.RESOLVIDO);
        chamadoAna.setResolucao("Driver reinstalado.");
        chamadoAna.setResolvidoEm(Instant.now().minus(2, ChronoUnit.DAYS));

        when(chamadoRepository.findDetalheByIdAndSolicitanteId(chamadoAna.getId(), solicitanteAna.getId()))
            .thenReturn(Optional.of(chamadoAna));
        when(registroContatoRepository.save(any(RegistroContato.class))).thenAnswer(inv -> {
            RegistroContato rc = inv.getArgument(0);
            rc.setId(UUID.randomUUID());
            return rc;
        });

        SolicitanteChamadoDetalheResponse resp = service.enviarMensagem(
            chamadoAna.getId(), new MensagemPortalRequest("O problema voltou a ocorrer hoje pela manhã."));

        assertEquals(StatusChamado.REABERTO, resp.status());
        assertNull(chamadoAna.getResolvidoEm());
        verify(eventoHistoricoService).registrar(eq(chamadoAna), eq(TipoEvento.CHAMADO_REABERTO), eq(usuarioAna), any());
    }

    @Test
    void t182DeveBloquearReaberturaApos7DiasEConsentirConfirmacaoDeSolucaoParaFechado() {
        chamadoAna.setStatus(StatusChamado.RESOLVIDO);
        chamadoAna.setResolucao("Driver reinstalado.");
        chamadoAna.setResolvidoEm(Instant.now().minus(8, ChronoUnit.DAYS));

        when(chamadoRepository.findDetalheByIdAndSolicitanteId(chamadoAna.getId(), solicitanteAna.getId()))
            .thenReturn(Optional.of(chamadoAna));

        assertThrows(OperacaoNaoPermitidaException.class, () ->
            service.enviarMensagem(chamadoAna.getId(), new MensagemPortalRequest("Ainda com defeito após 8 dias.")));
        verify(registroContatoRepository, never()).save(any());

        chamadoAna.setResolvidoEm(Instant.now().minus(1, ChronoUnit.DAYS));
        SolicitanteChamadoDetalheResponse fechado = service.confirmarResolucao(chamadoAna.getId());
        assertEquals(StatusChamado.FECHADO, fechado.status());
        assertNotNull(fechado.fechadoEm());
        assertTrue(chamadoAna.getStatus() == StatusChamado.FECHADO);
        verify(eventoHistoricoService).registrar(eq(chamadoAna), eq(TipoEvento.CHAMADO_FECHADO), eq(usuarioAna), any());
    }
}
