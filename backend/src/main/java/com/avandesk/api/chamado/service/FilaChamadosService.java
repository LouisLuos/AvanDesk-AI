package com.avandesk.api.chamado.service;

import com.avandesk.api.chamado.dto.ChamadoResumoResponse;
import com.avandesk.api.chamado.dto.FilaChamadosResponse;
import com.avandesk.api.chamado.dto.FiltroChamados;
import com.avandesk.api.chamado.dto.OrdenacaoFila;
import com.avandesk.api.chamado.dto.TotalPorResponsavelResponse;
import com.avandesk.api.chamado.dto.TotalPorUnidadeResponse;
import com.avandesk.api.chamado.entity.Chamado;
import com.avandesk.api.chamado.entity.StatusChamado;
import com.avandesk.api.chamado.repository.ChamadoRepository;
import com.avandesk.api.chamado.repository.ChamadoSpecification;
import com.avandesk.api.chamado.repository.EventoHistoricoRepository;
import com.avandesk.api.chamado.repository.EventoHistoricoRepository.UltimaAtualizacao;
import com.avandesk.api.core.exception.RegraNegocioException;
import com.avandesk.api.usuario.entity.Usuario;
import com.avandesk.api.usuario.service.UsuarioLogadoService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Fila de chamados (HU14): lista paginada, do mais recente para o mais antigo, com filtros que se somam.
 */
@Service
@RequiredArgsConstructor
public class FilaChamadosService {

    public static final int TAMANHO_PADRAO = 20;
    public static final int TAMANHO_MAXIMO = 100;
    public static final int DIAS_PADRAO_UNIDADE = 30;
    public static final int DIAS_MAXIMO_UNIDADE = 365;

    /** Ordem fixa: o cliente não escolhe o campo, para não ordenar por qualquer coluna. */
    private static final Sort MAIS_RECENTES_PRIMEIRO =
        Sort.by(Sort.Order.desc("abertoEm"), Sort.Order.desc("id"));

    private final ChamadoRepository chamadoRepository;
    private final EventoHistoricoRepository eventoHistoricoRepository;
    private final UsuarioLogadoService usuarioLogadoService;

    /**
     * @param meus quando true, só os chamados do usuário autenticado (descoberto pelo token, não pelo
     *             cliente). Se vier junto com outro {@code responsavelId}, o resultado é vazio, porque
     *             os filtros se somam.
     */
    @Transactional(readOnly = true)
    public FilaChamadosResponse listar(FiltroChamados filtro, boolean meus, int pagina, int tamanho) {
        return listar(filtro, meus, pagina, tamanho, OrdenacaoFila.PADRAO);
    }

    @Transactional(readOnly = true)
    public FilaChamadosResponse listar(
        FiltroChamados filtro, boolean meus, int pagina, int tamanho, OrdenacaoFila ordenacao
    ) {
        validarPaginacao(pagina, tamanho);
        Usuario logadoParaMeus = meus ? usuarioLogadoService.obterUsuarioLogado() : null;
        Usuario logadoParaEscopo = logadoParaMeus != null
            ? logadoParaMeus
            : (possuiRoleGestorUnidade() ? obterUsuarioAutenticadoOpcional() : null);

        FiltroChamados filtroComEscopo = aplicarEscopoGestor(filtro, logadoParaEscopo);
        FiltroChamados filtroFinal = meus
            ? comResponsavelLogado(filtroComEscopo, logadoParaMeus.getId())
            : filtroComEscopo;
        if (filtroFinal == null) {
            return paginaVazia(pagina, tamanho);
        }

        Specification<Chamado> spec = ChamadoSpecification.de(filtroFinal);
        OrdenacaoFila ordem = ordenacao == null ? OrdenacaoFila.PADRAO : ordenacao;
        Page<Chamado> resultado = switch (ordem) {
            case PADRAO -> chamadoRepository.findAll(spec, PageRequest.of(pagina, tamanho, MAIS_RECENTES_PRIMEIRO));
            case ATUALIZADO_DESC ->
                chamadoRepository.listarOrdenadoPorAtualizacao(spec, PageRequest.of(pagina, tamanho), false);
            case ATUALIZADO_ASC ->
                chamadoRepository.listarOrdenadoPorAtualizacao(spec, PageRequest.of(pagina, tamanho), true);
        };
        Map<UUID, Instant> atualizacoes = ultimasAtualizacoes(resultado.getContent());
        List<ChamadoResumoResponse> itens = resultado.getContent().stream()
            .map(chamado -> ChamadoResumoResponse.de(chamado, atualizacoes.get(chamado.getId())))
            .toList();

        Specification<Chamado> filtroSemStatus = ChamadoSpecification.de(filtroFinal.semStatus());
        return new FilaChamadosResponse(itens, pagina, tamanho, resultado.getTotalElements(),
            resultado.getTotalPages(), totaisPorStatus(filtroSemStatus),
            chamadoRepository.contarEstourados(filtroSemStatus));
    }

    private static void validarPaginacao(int pagina, int tamanho) {
        if (pagina < 0) {
            throw new RegraNegocioException("O parâmetro 'page' deve ser 0 ou maior.");
        }
        if (tamanho < 1 || tamanho > TAMANHO_MAXIMO) {
            throw new RegraNegocioException(
                "O parâmetro 'size' deve estar entre 1 e %d.".formatted(TAMANHO_MAXIMO));
        }
    }

    /** Devolve null quando o filtro pede outro responsável junto com "meus": não há resultado possível. */
    private static FiltroChamados comResponsavelLogado(FiltroChamados filtro, UUID eu) {
        if (filtro.responsavelId() != null && !filtro.responsavelId().equals(eu)) {
            return null;
        }
        return filtro.comResponsavel(eu);
    }

    private Map<UUID, Instant> ultimasAtualizacoes(List<Chamado> chamados) {
        if (chamados.isEmpty()) {
            return Map.of();
        }
        List<UUID> ids = chamados.stream().map(Chamado::getId).toList();
        return eventoHistoricoRepository.buscarUltimaAtualizacao(ids).stream()
            .filter(linha -> linha.getUltimaAtualizacao() != null)
            .collect(Collectors.toMap(UltimaAtualizacao::getChamadoId, UltimaAtualizacao::getUltimaAtualizacao));
    }

    /** Chamados em andamento de cada responsável, para a gestão da equipe (HU10). */
    @Transactional(readOnly = true)
    public List<TotalPorResponsavelResponse> totaisPorResponsavel() {
        return chamadoRepository.contarEmAndamentoPorResponsavel().entrySet().stream()
            .map(total -> new TotalPorResponsavelResponse(total.getKey(), total.getValue()))
            .toList();
    }

    /** Chamados abertos em cada unidade nos últimos {@code dias} dias, para a gestão de unidades (HU11). */
    @Transactional(readOnly = true)
    public List<TotalPorUnidadeResponse> totaisPorUnidade(int dias) {
        if (dias < 1 || dias > DIAS_MAXIMO_UNIDADE) {
            throw new RegraNegocioException(
                "O parâmetro 'dias' deve estar entre 1 e %d.".formatted(DIAS_MAXIMO_UNIDADE));
        }
        Instant desde = Instant.now().minus(dias, ChronoUnit.DAYS);
        Usuario logado = obterUsuarioAutenticadoOpcional();
        Set<UUID> permitidas = logado != null && logado.ehGestorUnidade() ? logado.idsUnidadesGerenciadas() : null;
        return chamadoRepository.contarPorUnidadeDesde(desde).entrySet().stream()
            .filter(total -> permitidas == null || permitidas.contains(total.getKey()))
            .map(total -> new TotalPorUnidadeResponse(total.getKey(), total.getValue()))
            .toList();
    }

    private static FiltroChamados aplicarEscopoGestor(FiltroChamados filtro, Usuario logado) {
        if (logado == null || !logado.ehGestorUnidade()) {
            return filtro;
        }
        Set<UUID> permitidas = logado.idsUnidadesGerenciadas();
        if (permitidas.isEmpty()) {
            throw new AccessDeniedException("Gestor de unidade não possui unidade vinculada.");
        }
        if (filtro.unidadeId() != null && !permitidas.contains(filtro.unidadeId())) {
            throw new AccessDeniedException(
                "Acesso negado: o gestor só pode consultar chamados da sua unidade.");
        }
        return filtro.comUnidadesPermitidas(permitidas);
    }

    private static boolean possuiRoleGestorUnidade() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getAuthorities() == null) {
            return false;
        }
        return auth.getAuthorities().stream()
            .anyMatch(a -> "ROLE_GESTOR_UNIDADE".equals(a.getAuthority()));
    }

    private Usuario obterUsuarioAutenticadoOpcional() {
        try {
            return usuarioLogadoService.obterUsuarioLogado();
        } catch (IllegalStateException ex) {
            return null;
        }
    }

    /** Conta com os mesmos filtros, menos o de status, para os cartões continuarem mostrando todos os status. */
    private Map<StatusChamado, Long> totaisPorStatus(Specification<Chamado> filtroSemStatus) {
        Map<StatusChamado, Long> contagem = chamadoRepository.contarPorStatus(filtroSemStatus);
        return comTodosOsStatus(contagem);
    }

    private static Map<StatusChamado, Long> comTodosOsStatus(Map<StatusChamado, Long> contagem) {
        Map<StatusChamado, Long> totais = new EnumMap<>(StatusChamado.class);
        for (StatusChamado status : StatusChamado.values()) {
            totais.put(status, Objects.requireNonNullElse(contagem.get(status), 0L));
        }
        return totais;
    }

    private static FilaChamadosResponse paginaVazia(int pagina, int tamanho) {
        return new FilaChamadosResponse(List.of(), pagina, tamanho, 0, 0, comTodosOsStatus(Map.of()), 0L);
    }
}
