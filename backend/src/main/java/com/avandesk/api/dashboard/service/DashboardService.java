package com.avandesk.api.dashboard.service;

import com.avandesk.api.chamado.entity.OrigemDado;
import com.avandesk.api.core.config.NexoProperties;
import com.avandesk.api.core.exception.RegraNegocioException;
import com.avandesk.api.dashboard.dto.DashboardMetricasResponse;
import com.avandesk.api.dashboard.dto.DashboardMetricasResponse.AlertasProcessoDto;
import com.avandesk.api.dashboard.dto.DashboardMetricasResponse.IndicadoresProcessoDto;
import com.avandesk.api.dashboard.dto.DashboardMetricasResponse.KpiChamadosAbertosDto;
import com.avandesk.api.dashboard.dto.DashboardMetricasResponse.KpiMetaPercentualDto;
import com.avandesk.api.dashboard.dto.DashboardMetricasResponse.KpiTempoResolucaoDto;
import com.avandesk.api.dashboard.dto.DashboardMetricasResponse.KpisPrincipaisDto;
import com.avandesk.api.dashboard.dto.DashboardMetricasResponse.PeriodoAnalisadoDto;
import com.avandesk.api.dashboard.repository.DashboardRepository;
import com.avandesk.api.dashboard.repository.DashboardRepository.ResumoIndicadoresRow;
import com.avandesk.api.usuario.entity.Usuario;
import com.avandesk.api.usuario.service.UsuarioLogadoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class DashboardService {

    public static final double META_INICIAL_RASTREABILIDADE_M01 = 90.0;
    public static final double META_INICIAL_SLA_M04 = 80.0;
    public static final double LIMIAR_ALERTA_DIVERGENCIA_M08 = 30.0;
    public static final double LIMIAR_ALERTA_TEMPO_TELA_M11_SEGUNDOS = 60.0;
    private static final Duration JANELA_PADRAO = Duration.ofDays(30);

    private final DashboardRepository dashboardRepository;
    private final NexoProperties nexoProperties;
    private final UsuarioLogadoService usuarioLogadoService;

    @Autowired
    public DashboardService(
        DashboardRepository dashboardRepository,
        NexoProperties nexoProperties,
        UsuarioLogadoService usuarioLogadoService
    ) {
        this.dashboardRepository = dashboardRepository;
        this.nexoProperties = nexoProperties;
        this.usuarioLogadoService = usuarioLogadoService;
    }

    public DashboardService(DashboardRepository dashboardRepository, NexoProperties nexoProperties) {
        this(dashboardRepository, nexoProperties, null);
    }

    @Transactional(readOnly = true)
    public DashboardMetricasResponse consultarMetricas(Instant inicio, Instant fim, UUID unidadeId) {
        EscopoUnidades escopo = resolverEscopoUnidades(unidadeId);
        Collection<UUID> unidadeIdsFiltro = escopo.unidadeIds();
        UUID unidadeEfetiva = escopo.unidadeEfetiva();

        Instant fimEfetivo = (fim != null ? fim : Instant.now()).truncatedTo(ChronoUnit.MICROS);
        Instant inicioEfetivo = (inicio != null ? inicio : fimEfetivo.minus(JANELA_PADRAO))
            .truncatedTo(ChronoUnit.MICROS);

        if (inicioEfetivo.isAfter(fimEfetivo)) {
            throw new RegraNegocioException("A data inicial do filtro não pode ser posterior à data final.");
        }

        Duration duracaoPeriodo = Duration.between(inicioEfetivo, fimEfetivo);
        if (duracaoPeriodo.isZero()) {
            duracaoPeriodo = Duration.ofDays(1);
        }
        Instant fimPeriodoAnterior = inicioEfetivo;
        Instant inicioPeriodoAnterior = inicioEfetivo.minus(duracaoPeriodo);

        OrigemDado origemDado = nexoProperties.origemDado();

        ResumoIndicadoresRow resumo = dashboardRepository.buscarResumoIndicadores(
            inicioEfetivo, fimEfetivo, inicioPeriodoAnterior, fimPeriodoAnterior, unidadeIdsFiltro, origemDado
        );

        KpisPrincipaisDto kpis = montarKpisPrincipais(resumo);

        IndicadoresProcessoDto indicadores97 = new IndicadoresProcessoDto(
            arredondar(resumo.ttMedioSegundos()),
            arredondar(resumo.tprMedioSegundos()),
            arredondar(resumo.trMedioAtualSegundos()),
            arredondar(resumo.trP90AtualSegundos()),
            arredondar(resumo.m06TaxaReabertura()),
            arredondar(resumo.m07TaxaDuplicidade()),
            resumo.m07TotalDuplicados(),
            arredondar(resumo.m11MedioSegundos()),
            arredondar(resumo.m08PercentualDivergencia()),
            resumo.m12IncidentesPrivacidade()
        );

        AlertasProcessoDto alertas = new AlertasProcessoDto(
            indicadores97.m08PercentualDivergenciaPrioridade() > LIMIAR_ALERTA_DIVERGENCIA_M08,
            indicadores97.m11TempoRegistroMedioSegundos() > LIMIAR_ALERTA_TEMPO_TELA_M11_SEGUNDOS,
            indicadores97.m12IncidentesPrivacidade() > 0
        );

        return new DashboardMetricasResponse(
            new PeriodoAnalisadoDto(inicioEfetivo, fimEfetivo, inicioPeriodoAnterior, fimPeriodoAnterior, unidadeEfetiva),
            kpis,
            indicadores97,
            alertas,
            dashboardRepository.buscarChamadosPorUnidade(inicioEfetivo, fimEfetivo, escopo.unidadesVisiveisGrafico(), origemDado),
            dashboardRepository.buscarChamadosAbertosPorResponsavel(inicioEfetivo, fimEfetivo, unidadeIdsFiltro, origemDado),
            dashboardRepository.buscarSlaPorPrioridade(inicioEfetivo, fimEfetivo, unidadeIdsFiltro, origemDado),
            dashboardRepository.buscarProblemasRecorrentes(inicioEfetivo, fimEfetivo, unidadeIdsFiltro, origemDado),
            dashboardRepository.buscarTempoEmTerceiros(inicioEfetivo, fimEfetivo, unidadeIdsFiltro, origemDado),
            dashboardRepository.buscarVolumePorCategoria(inicioEfetivo, fimEfetivo, unidadeIdsFiltro, origemDado),
            dashboardRepository.buscarVolumePorEquipamento(inicioEfetivo, fimEfetivo, unidadeIdsFiltro, origemDado)
        );
    }

    private EscopoUnidades resolverEscopoUnidades(UUID unidadeIdSolicitada) {
        Usuario logado = obterUsuarioAutenticadoOpcional();
        if (logado == null || !logado.ehGestorUnidade()) {
            Collection<UUID> filtro = unidadeIdSolicitada != null ? List.of(unidadeIdSolicitada) : null;
            return new EscopoUnidades(filtro, unidadeIdSolicitada, null);
        }
        Set<UUID> permitidas = logado.idsUnidadesGerenciadas();
        if (permitidas.isEmpty()) {
            throw new AccessDeniedException("Gestor de unidade não possui unidades ativas associadas.");
        }
        if (unidadeIdSolicitada != null) {
            if (!permitidas.contains(unidadeIdSolicitada)) {
                throw new AccessDeniedException(
                    "Acesso negado: o gestor só pode consultar métricas da(s) sua(s) unidade(s).");
            }
            return new EscopoUnidades(List.of(unidadeIdSolicitada), unidadeIdSolicitada, permitidas);
        }
        UUID unidadeUnica = permitidas.size() == 1 ? permitidas.iterator().next() : null;
        return new EscopoUnidades(permitidas, unidadeUnica, permitidas);
    }

    private Usuario obterUsuarioAutenticadoOpcional() {
        if (usuarioLogadoService == null) {
            return null;
        }
        try {
            return usuarioLogadoService.obterUsuarioLogado();
        } catch (IllegalStateException ex) {
            return null;
        }
    }

    private record EscopoUnidades(
        Collection<UUID> unidadeIds,
        UUID unidadeEfetiva,
        Collection<UUID> unidadesVisiveisGrafico
    ) {
    }

    private static KpisPrincipaisDto montarKpisPrincipais(ResumoIndicadoresRow r) {
        Double variacaoChamados = r.totalAnterior() > 0
            ? arredondar(((r.totalAtual() - r.totalAnterior()) * 100.0) / r.totalAnterior())
            : null;

        boolean temBaseResolucaoComparativa = r.resolvidosAtual() > 0 && r.resolvidosAnterior() > 0;
        Double diferencaMediana = temBaseResolucaoComparativa
            ? arredondar(r.trMedianoAtualSegundos() - r.trMedianoAnteriorSegundos())
            : null;
        Double diferencaMedia = temBaseResolucaoComparativa
            ? arredondar(r.trMedioAtualSegundos() - r.trMedioAnteriorSegundos())
            : null;

        double pctRastreaveis = calcularPercentual(r.rastreaveisConformes(), r.rastreaveisAvaliados());
        double pctSla = calcularPercentual(r.slaConformes(), r.slaAvaliados());

        return new KpisPrincipaisDto(
            new KpiChamadosAbertosDto(r.totalAtual(), r.totalAnterior(), variacaoChamados),
            new KpiTempoResolucaoDto(
                arredondar(r.trMedianoAtualSegundos()),
                arredondar(r.trMedioAtualSegundos()),
                arredondar(r.trP90AtualSegundos()),
                diferencaMediana,
                diferencaMedia
            ),
            new KpiMetaPercentualDto(
                pctRastreaveis,
                META_INICIAL_RASTREABILIDADE_M01,
                r.rastreaveisAvaliados() > 0 && pctRastreaveis >= META_INICIAL_RASTREABILIDADE_M01,
                r.rastreaveisAvaliados(),
                r.rastreaveisConformes()
            ),
            new KpiMetaPercentualDto(
                pctSla,
                META_INICIAL_SLA_M04,
                r.slaAvaliados() > 0 && pctSla >= META_INICIAL_SLA_M04,
                r.slaAvaliados(),
                r.slaConformes()
            )
        );
    }

    private static double calcularPercentual(long conformes, long avaliados) {
        if (avaliados == 0) {
            return 0.0;
        }
        return arredondar((conformes * 100.0) / avaliados);
    }

    private static double arredondar(double valor) {
        return Math.round(valor * 100.0) / 100.0;
    }
}
