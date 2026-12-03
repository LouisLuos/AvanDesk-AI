package com.avandesk.api.dashboard.service;

import com.avandesk.api.chamado.entity.OrigemDado;
import com.avandesk.api.core.config.NexoProperties;
import com.avandesk.api.core.exception.RegraNegocioException;
import com.avandesk.api.dashboard.dto.AgrupamentoVolumeBarras;
import com.avandesk.api.dashboard.dto.DashboardResumoResponse;
import com.avandesk.api.dashboard.dto.DashboardResumoResponse.PeriodoEscopoDto;
import com.avandesk.api.dashboard.dto.DistribuicaoPrioridadesResponse;
import com.avandesk.api.dashboard.dto.DistribuicaoPrioridadesResponse.ItemPrioridadeDto;
import com.avandesk.api.dashboard.dto.VolumeBarrasResponse;
import com.avandesk.api.dashboard.dto.VolumeBarrasResponse.ItemVolumeBarrasDto;
import com.avandesk.api.dashboard.repository.DashboardRepository;
import com.avandesk.api.dashboard.repository.DashboardRepository.DistribuicaoPrioridadeRow;
import com.avandesk.api.dashboard.repository.DashboardRepository.ResumoPainelHu23Row;
import com.avandesk.api.dashboard.repository.DashboardRepository.VolumeBarraRow;
import com.avandesk.api.usuario.entity.PerfilUsuario;
import com.avandesk.api.usuario.entity.Usuario;
import com.avandesk.api.usuario.service.UsuarioLogadoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Serviço dedicado ao Painel de Métricas e SLA (HU23),
 * garantindo segregação de escopo para GESTOR_UNIDADE e isolamento por OrigemDado do ambiente.
 */
@Service
public class DashboardPainelService {

    private static final Duration JANELA_PADRAO = Duration.ofDays(30);

    private static final List<DefinicaoPrioridade> ORDEM_PRIORIDADES = List.of(
        new DefinicaoPrioridade("ALTA", "P1", "Alta · P1"),
        new DefinicaoPrioridade("MEDIA", "P2", "Média · P2"),
        new DefinicaoPrioridade("BAIXA", "P3", "Baixa · P3"),
        new DefinicaoPrioridade("SEM_PRIORIDADE", "SEM_PRIORIDADE", "Sem Prioridade")
    );

    private final DashboardRepository dashboardRepository;
    private final UsuarioLogadoService usuarioLogadoService;
    private final NexoProperties nexoProperties;

    @Autowired
    public DashboardPainelService(
        DashboardRepository dashboardRepository,
        UsuarioLogadoService usuarioLogadoService,
        NexoProperties nexoProperties
    ) {
        this.dashboardRepository = dashboardRepository;
        this.usuarioLogadoService = usuarioLogadoService;
        this.nexoProperties = nexoProperties;
    }

    public DashboardPainelService(
        DashboardRepository dashboardRepository,
        UsuarioLogadoService usuarioLogadoService
    ) {
        this(dashboardRepository, usuarioLogadoService, new NexoProperties(OrigemDado.REAL));
    }

    @Transactional(readOnly = true)
    public DashboardResumoResponse obterResumo(
        Instant inicio,
        Instant fim,
        UUID unidadeId,
        UUID categoriaId
    ) {
        JanelaPeriodo janela = resolverJanela(inicio, fim);
        EscopoUnidade escopo = resolverEscopoUnidade(unidadeId);

        ResumoPainelHu23Row row = dashboardRepository.buscarResumoPainelHu23(
            janela.inicio(), janela.fim(), escopo.unidadeId(), categoriaId, nexoProperties.origemDado()
        );

        double percentualNoPrazo = calcularPercentual(
            row.resolvidosDentroPrazo(), row.totalResolvidosAvaliados()
        );

        return new DashboardResumoResponse(
            new PeriodoEscopoDto(janela.inicio(), janela.fim(), escopo.unidadeId(), escopo.unidadeNome()),
            row.totalEmAberto(),
            percentualNoPrazo,
            row.totalResolvidosAvaliados(),
            row.totalEstourados(),
            arredondar(row.tprMedioSegundos()),
            arredondar(row.trMedioSegundos())
        );
    }

    @Transactional(readOnly = true)
    public VolumeBarrasResponse obterVolumeBarras(
        Instant inicio,
        Instant fim,
        UUID unidadeId,
        UUID categoriaId,
        AgrupamentoVolumeBarras agrupamento
    ) {
        JanelaPeriodo janela = resolverJanela(inicio, fim);
        EscopoUnidade escopo = resolverEscopoUnidade(unidadeId);
        AgrupamentoVolumeBarras eixo = agrupamento != null ? agrupamento : AgrupamentoVolumeBarras.DIARIO;

        List<VolumeBarraRow> rows = dashboardRepository.buscarVolumeBarrasHu23(
            janela.inicio(), janela.fim(), escopo.unidadeId(), categoriaId, eixo, nexoProperties.origemDado()
        );

        long totalGeral = rows.stream().mapToLong(VolumeBarraRow::volume).sum();

        List<ItemVolumeBarrasDto> itens = rows.stream()
            .map(r -> new ItemVolumeBarrasDto(
                r.chave(),
                r.rotulo(),
                r.volume(),
                calcularPercentual(r.volume(), totalGeral)
            ))
            .toList();

        return new VolumeBarrasResponse(eixo, totalGeral, itens);
    }

    @Transactional(readOnly = true)
    public DistribuicaoPrioridadesResponse obterDistribuicaoPrioridades(
        Instant inicio,
        Instant fim,
        UUID unidadeId,
        UUID categoriaId
    ) {
        JanelaPeriodo janela = resolverJanela(inicio, fim);
        EscopoUnidade escopo = resolverEscopoUnidade(unidadeId);

        List<DistribuicaoPrioridadeRow> rows = dashboardRepository.buscarDistribuicaoPrioridadesHu23(
            janela.inicio(), janela.fim(), escopo.unidadeId(), categoriaId, nexoProperties.origemDado()
        );

        Map<String, Long> porPrioridade = rows.stream()
            .collect(Collectors.toMap(
                DistribuicaoPrioridadeRow::prioridade,
                DistribuicaoPrioridadeRow::quantidade,
                Long::sum
            ));

        long totalGeral = porPrioridade.values().stream().mapToLong(Long::longValue).sum();

        List<ItemPrioridadeDto> itens = ORDEM_PRIORIDADES.stream()
            .map(def -> {
                long qtd = porPrioridade.getOrDefault(def.chave(), 0L);
                return new ItemPrioridadeDto(
                    def.chave(),
                    def.codigo(),
                    def.rotulo(),
                    qtd,
                    calcularPercentual(qtd, totalGeral)
                );
            })
            .toList();

        return new DistribuicaoPrioridadesResponse(totalGeral, itens);
    }

    private EscopoUnidade resolverEscopoUnidade(UUID unidadeIdSolicitada) {
        Usuario usuario = usuarioLogadoService.obterUsuarioLogado();
        if (usuario.getPerfil() == PerfilUsuario.GESTOR_UNIDADE) {
            if (usuario.getUnidade() == null) {
                throw new AccessDeniedException("Gestor de unidade sem unidade vinculada.");
            }
            UUID unidadeDoGestor = usuario.getUnidade().getId();
            if (unidadeIdSolicitada != null && !unidadeIdSolicitada.equals(unidadeDoGestor)) {
                throw new AccessDeniedException("Gestor de unidade só pode consultar dados da própria unidade.");
            }
            return new EscopoUnidade(unidadeDoGestor, usuario.getUnidade().getNome());
        }
        return new EscopoUnidade(unidadeIdSolicitada, null);
    }

    private static JanelaPeriodo resolverJanela(Instant inicio, Instant fim) {
        Instant fimEfetivo = (fim != null ? fim : Instant.now()).truncatedTo(ChronoUnit.MICROS);
        Instant inicioEfetivo = (inicio != null ? inicio : fimEfetivo.minus(JANELA_PADRAO))
            .truncatedTo(ChronoUnit.MICROS);

        if (inicioEfetivo.isAfter(fimEfetivo)) {
            throw new RegraNegocioException("A data inicial do filtro não pode ser posterior à data final.");
        }
        return new JanelaPeriodo(inicioEfetivo, fimEfetivo);
    }

    private static double calcularPercentual(long parte, long total) {
        if (total <= 0) {
            return 0.0;
        }
        return arredondar((parte * 100.0) / total);
    }

    private static double arredondar(double valor) {
        return Math.round(valor * 100.0) / 100.0;
    }

    private record JanelaPeriodo(Instant inicio, Instant fim) {}
    private record EscopoUnidade(UUID unidadeId, String unidadeNome) {}
    private record DefinicaoPrioridade(String chave, String codigo, String rotulo) {}
}
