package com.avandesk.api.solicitante.service;

import com.avandesk.api.catalogo.dto.CategoriaResponse;
import com.avandesk.api.catalogo.dto.SistemaEquipamentoResponse;
import com.avandesk.api.catalogo.repository.CategoriaRepository;
import com.avandesk.api.catalogo.repository.SistemaEquipamentoRepository;
import com.avandesk.api.chamado.dto.ChamadoResponse;
import com.avandesk.api.chamado.entity.CanalOrigem;
import com.avandesk.api.chamado.entity.Chamado;
import com.avandesk.api.chamado.entity.DirecaoContato;
import com.avandesk.api.chamado.entity.RegistroContato;
import com.avandesk.api.chamado.entity.Solicitante;
import com.avandesk.api.chamado.entity.StatusChamado;
import com.avandesk.api.chamado.entity.TipoEvento;
import com.avandesk.api.chamado.repository.ChamadoRepository;
import com.avandesk.api.chamado.repository.EventoHistoricoRepository;
import com.avandesk.api.chamado.repository.EventoHistoricoRepository.UltimaAtualizacao;
import com.avandesk.api.chamado.repository.RegistroContatoRepository;
import com.avandesk.api.chamado.repository.SolicitanteRepository;
import com.avandesk.api.chamado.service.ChamadoService;
import com.avandesk.api.chamado.service.EventoHistoricoService;
import com.avandesk.api.core.exception.OperacaoNaoPermitidaException;
import com.avandesk.api.core.exception.RecursoNaoEncontradoException;
import com.avandesk.api.core.exception.RegraNegocioException;
import com.avandesk.api.solicitante.dto.MensagemPortalRequest;
import com.avandesk.api.solicitante.dto.MensagemPortalResponse;
import com.avandesk.api.solicitante.dto.SolicitanteChamadoDetalheResponse;
import com.avandesk.api.solicitante.dto.SolicitanteChamadoRequest;
import com.avandesk.api.solicitante.dto.SolicitanteChamadoResumoResponse;
import com.avandesk.api.solicitante.dto.SolicitanteListaChamadosResponse;
import com.avandesk.api.solicitante.dto.SolicitanteOpcoesResponse;
import com.avandesk.api.unidade.dto.UnidadeResumoResponse;
import com.avandesk.api.unidade.repository.UnidadeRepository;
import com.avandesk.api.usuario.entity.PerfilUsuario;
import com.avandesk.api.usuario.entity.Usuario;
import com.avandesk.api.usuario.service.UsuarioLogadoService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Casos de uso exclusivos do Portal do Solicitante (HU18 / T18.1 / T18.2).
 * Garante isolamento estrito por {@code solicitante_id} autenticado (404 anti-IDOR)
 * e filtragem absoluta de notas internas ({@code interna = false}).
 */
@Service
@RequiredArgsConstructor
public class SolicitanteChamadoService {

    private static final int TAMANHO_PADRAO = 20;
    private static final int TAMANHO_MAXIMO = 50;

    private final ChamadoRepository chamadoRepository;
    private final SolicitanteRepository solicitanteRepository;
    private final RegistroContatoRepository registroContatoRepository;
    private final EventoHistoricoRepository eventoHistoricoRepository;
    private final EventoHistoricoService eventoHistoricoService;
    private final ChamadoService chamadoService;
    private final UsuarioLogadoService usuarioLogadoService;
    private final UnidadeRepository unidadeRepository;
    private final CategoriaRepository categoriaRepository;
    private final SistemaEquipamentoRepository sistemaEquipamentoRepository;

    @Transactional(readOnly = true)
    public SolicitanteOpcoesResponse obterOpcoes() {
        Usuario usuario = exigirSolicitanteAutenticado();
        List<UnidadeResumoResponse> unidades = unidadeRepository.findByAtivoOrderByNomeAsc(true).stream()
            .map(UnidadeResumoResponse::de)
            .toList();
        List<CategoriaResponse> categorias = categoriaRepository.findByAtivoTrueOrderByNomeAsc().stream()
            .map(CategoriaResponse::de)
            .toList();
        List<SistemaEquipamentoResponse> sistemas = sistemaEquipamentoRepository.findByAtivoTrueOrderByNomeAsc().stream()
            .map(SistemaEquipamentoResponse::de)
            .toList();
        UUID unidadePadraoId = usuario.getUnidade() != null ? usuario.getUnidade().getId() : null;
        return new SolicitanteOpcoesResponse(unidadePadraoId, unidades, categorias, sistemas);
    }

    @Transactional
    public ChamadoResponse abrirChamado(SolicitanteChamadoRequest request) {
        Usuario usuario = exigirSolicitanteAutenticado();
        Solicitante solicitante = resolverOuCriarSolicitante(usuario);
        UUID unidadeId = request.unidadeId() != null
            ? request.unidadeId()
            : (usuario.getUnidade() != null ? usuario.getUnidade().getId() : null);
        if (unidadeId == null) {
            throw new RegraNegocioException("Informe a unidade para abrir o chamado.");
        }
        return chamadoService.registrarPeloPortal(
            unidadeId,
            solicitante,
            usuario,
            request.descricao(),
            request.categoriaId(),
            request.sistemaEquipamentoId()
        );
    }

    @Transactional(readOnly = true)
    public SolicitanteListaChamadosResponse listarMeusChamados(int pagina, int tamanho) {
        Usuario usuario = exigirSolicitanteAutenticado();
        Solicitante solicitante = localizarSolicitante(usuario);
        int paginaSegura = Math.max(0, pagina);
        int tamanhoSeguro = Math.min(Math.max(1, tamanho <= 0 ? TAMANHO_PADRAO : tamanho), TAMANHO_MAXIMO);

        if (solicitante == null) {
            return new SolicitanteListaChamadosResponse(List.of(), paginaSegura, tamanhoSeguro, 0, 0);
        }

        Page<Chamado> page = chamadoRepository.findBySolicitanteIdOrderByAbertoEmDesc(
            solicitante.getId(), PageRequest.of(paginaSegura, tamanhoSeguro));
        if (page.isEmpty()) {
            return new SolicitanteListaChamadosResponse(List.of(), paginaSegura, tamanhoSeguro, 0, 0);
        }

        List<UUID> ids = page.getContent().stream().map(Chamado::getId).toList();
        Map<UUID, Instant> ultimas = eventoHistoricoRepository.buscarUltimaAtualizacao(ids).stream()
            .collect(Collectors.toMap(UltimaAtualizacao::getChamadoId, UltimaAtualizacao::getUltimaAtualizacao));

        List<SolicitanteChamadoResumoResponse> itens = page.getContent().stream()
            .map(c -> SolicitanteChamadoResumoResponse.de(c, ultimas.get(c.getId())))
            .toList();

        return new SolicitanteListaChamadosResponse(
            itens, page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public SolicitanteChamadoDetalheResponse detalharMeuChamado(UUID chamadoId) {
        Usuario usuario = exigirSolicitanteAutenticado();
        Chamado chamado = buscarChamadoDoSolicitante(chamadoId, usuario);
        List<RegistroContato> mensagensPublicas =
            registroContatoRepository.findByChamadoIdAndInternaFalseOrderByOcorridoEmAsc(chamadoId);
        return SolicitanteChamadoDetalheResponse.de(chamado, mensagensPublicas, agora());
    }

    @Transactional(readOnly = true)
    public List<MensagemPortalResponse> listarMensagens(UUID chamadoId) {
        Usuario usuario = exigirSolicitanteAutenticado();
        buscarChamadoDoSolicitante(chamadoId, usuario);
        return registroContatoRepository.findByChamadoIdAndInternaFalseOrderByOcorridoEmAsc(chamadoId).stream()
            .map(MensagemPortalResponse::de)
            .toList();
    }

    @Transactional
    public SolicitanteChamadoDetalheResponse enviarMensagem(UUID chamadoId, MensagemPortalRequest request) {
        Usuario usuario = exigirSolicitanteAutenticado();
        Chamado chamado = buscarChamadoDoSolicitante(chamadoId, usuario);

        if (chamado.getStatus() == StatusChamado.MESCLADO && chamado.getChamadoPrincipal() != null) {
            throw new OperacaoNaoPermitidaException(
                "Este chamado foi mesclado ao %s. Continue a conversa por lá."
                    .formatted(chamado.getChamadoPrincipal().getCodigo()));
        }
        if (chamado.getStatus().encerrado()) {
            throw new OperacaoNaoPermitidaException(
                "Não é possível enviar mensagens em um chamado %s.".formatted(chamado.getStatus()));
        }

        Instant instante = agora();
        String conteudoLimpo = request.conteudo().trim();

        // Se estava RESOLVIDO, valida prazo RN20 (7 dias) antes de gravar a mensagem
        boolean reabriu = false;
        if (chamado.getStatus() == StatusChamado.RESOLVIDO) {
            chamado.reabrirPeloSolicitante(conteudoLimpo, instante, ChamadoService.PRAZO_REABERTURA);
            reabriu = true;
        }

        RegistroContato contato = new RegistroContato();
        contato.setChamado(chamado);
        contato.setSolicitante(chamado.getSolicitante());
        contato.setCanal(CanalOrigem.PORTAL);
        contato.setDirecao(DirecaoContato.RECEBIDO);
        contato.setConteudo(conteudoLimpo);
        contato.setOcorridoEm(instante);
        contato.setInterna(false);
        contato.setRegistradoPor(usuario);
        contato.setOrigemDado(chamado.getOrigemDado());
        registroContatoRepository.save(contato);

        Map<String, Object> dadosContato = new LinkedHashMap<>();
        dadosContato.put("registro_contato_id", contato.getId().toString());
        dadosContato.put("canal", CanalOrigem.PORTAL.name());
        dadosContato.put("direcao", DirecaoContato.RECEBIDO.name());
        eventoHistoricoService.registrar(chamado, TipoEvento.REGISTRO_DE_CONTATO_RECEBIDO, usuario, dadosContato);

        if (reabriu) {
            Map<String, Object> dadosReabertura = new LinkedHashMap<>();
            dadosReabertura.put("status_anterior", StatusChamado.RESOLVIDO.name());
            dadosReabertura.put("motivo_reabertura", conteudoLimpo);
            dadosReabertura.put("origem", CanalOrigem.PORTAL.name());
            eventoHistoricoService.registrar(chamado, TipoEvento.CHAMADO_REABERTO, usuario, dadosReabertura);
        } else if (chamado.destravarEsperaPorRetornoDoSolicitante()) {
            Map<String, Object> dadosRetorno = new LinkedHashMap<>();
            dadosRetorno.put("status_anterior", StatusChamado.AGUARDANDO.name());
            dadosRetorno.put("motivo_espera_anterior", "SOLICITANTE");
            dadosRetorno.put("origem", CanalOrigem.PORTAL.name());
            eventoHistoricoService.registrar(chamado, TipoEvento.RETORNO_RECEBIDO, usuario, dadosRetorno);
        }

        List<RegistroContato> mensagensPublicas =
            registroContatoRepository.findByChamadoIdAndInternaFalseOrderByOcorridoEmAsc(chamadoId);
        return SolicitanteChamadoDetalheResponse.de(chamado, mensagensPublicas, instante);
    }

    @Transactional
    public SolicitanteChamadoDetalheResponse confirmarResolucao(UUID chamadoId) {
        Usuario usuario = exigirSolicitanteAutenticado();
        Chamado chamado = buscarChamadoDoSolicitante(chamadoId, usuario);
        Instant instante = agora();

        chamado.confirmarSolucaoPeloSolicitante(instante);

        Map<String, Object> dados = new LinkedHashMap<>();
        dados.put("status_anterior", StatusChamado.RESOLVIDO.name());
        dados.put("confirmado_pelo_solicitante", true);
        eventoHistoricoService.registrar(chamado, TipoEvento.CHAMADO_FECHADO, usuario, dados);

        List<RegistroContato> mensagensPublicas =
            registroContatoRepository.findByChamadoIdAndInternaFalseOrderByOcorridoEmAsc(chamadoId);
        return SolicitanteChamadoDetalheResponse.de(chamado, mensagensPublicas, instante);
    }

    private Usuario exigirSolicitanteAutenticado() {
        Usuario usuario = usuarioLogadoService.obterUsuarioLogado();
        if (usuario.getPerfil() != PerfilUsuario.SOLICITANTE) {
            throw new AccessDeniedException("Acesso exclusivo para usuários com perfil SOLICITANTE.");
        }
        return usuario;
    }

    private Solicitante localizarSolicitante(Usuario usuario) {
        return solicitanteRepository.findByUsuarioId(usuario.getId())
            .or(() -> solicitanteRepository.findByEmail(usuario.getEmail().toLowerCase(Locale.ROOT))
                .filter(s -> s.getUsuario() == null || s.getUsuario().getId().equals(usuario.getId())))
            .orElse(null);
    }

    private Solicitante resolverOuCriarSolicitante(Usuario usuario) {
        Solicitante existente = localizarSolicitante(usuario);
        if (existente != null) {
            if (existente.getUsuario() == null) {
                existente.setUsuario(usuario);
            }
            if (existente.getNome() == null) {
                existente.setNome(usuario.getNome());
            }
            return existente;
        }
        Solicitante novo = new Solicitante();
        novo.setNome(usuario.getNome());
        novo.setEmail(usuario.getEmail().toLowerCase(Locale.ROOT));
        novo.setUsuario(usuario);
        return solicitanteRepository.save(novo);
    }

    private Chamado buscarChamadoDoSolicitante(UUID chamadoId, Usuario usuario) {
        Solicitante solicitante = localizarSolicitante(usuario);
        if (solicitante == null) {
            throw new RecursoNaoEncontradoException("Chamado não encontrado.");
        }
        return chamadoRepository.findDetalheByIdAndSolicitanteId(chamadoId, solicitante.getId())
            .orElseThrow(() -> new RecursoNaoEncontradoException("Chamado não encontrado."));
    }

    private static Instant agora() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
