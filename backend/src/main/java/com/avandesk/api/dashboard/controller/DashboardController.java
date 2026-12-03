package com.avandesk.api.dashboard.controller;

import com.avandesk.api.core.dto.ApiResponse;
import com.avandesk.api.dashboard.dto.AgrupamentoVolumeBarras;
import com.avandesk.api.dashboard.dto.DashboardMetricasResponse;
import com.avandesk.api.dashboard.dto.DashboardResumoResponse;
import com.avandesk.api.dashboard.dto.DistribuicaoPrioridadesResponse;
import com.avandesk.api.dashboard.dto.VolumeBarrasResponse;
import com.avandesk.api.dashboard.service.DashboardPainelService;
import com.avandesk.api.dashboard.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/dashboard")
@RequiredArgsConstructor
@Tag(name = "Dashboard", description = "Painel da Administração e indicadores executivos de SLA (HU08 e HU23)")
public class DashboardController {

    private static final String SO_LIDERANCA = "hasRole('LIDERANCA_TI')";
    private static final String LIDERANCA_OU_GESTOR = "hasAnyRole('LIDERANCA_TI', 'GESTOR_UNIDADE')";

    private final DashboardService dashboardService;
    private final DashboardPainelService dashboardPainelService;

    @GetMapping("/metricas")
    @PreAuthorize(LIDERANCA_OU_GESTOR)
    @Operation(
        summary = "Consulta KPIs, SLA, problemas recorrentes, tempo em terceiros e alertas da Seção 9.7 (HU08)",
        description = "LIDERANCA_TI visualiza todas as unidades (com filtro opcional); GESTOR_UNIDADE visualiza apenas sua unidade. Sem inicio/fim informados, considera os últimos 30 dias."
    )
    public ResponseEntity<ApiResponse<DashboardMetricasResponse>> obterMetricas(
        @RequestParam(required = false) Instant inicio,
        @RequestParam(required = false) Instant fim,
        @RequestParam(name = "unidade_id", required = false) UUID unidadeId
    ) {
        DashboardMetricasResponse metricas = dashboardService.consultarMetricas(inicio, fim, unidadeId);
        return ResponseEntity.ok(
            ApiResponse.sucesso(HttpStatus.OK, "Métricas do dashboard recuperadas com sucesso.", metricas)
        );
    }

    @GetMapping("/resumo")
    @PreAuthorize(LIDERANCA_OU_GESTOR)
    @Operation(
        summary = "Resumo de KPIs e SLA para Liderança e Gestor de Unidade (HU23)",
        description = "LIDERANCA_TI visualiza todas as unidades (com filtro opcional); GESTOR_UNIDADE visualiza apenas sua unidade. Filtra origem_dado = REAL."
    )
    public ResponseEntity<ApiResponse<DashboardResumoResponse>> obterResumo(
        @RequestParam(required = false) Instant inicio,
        @RequestParam(required = false) Instant fim,
        @RequestParam(name = "unidade_id", required = false) UUID unidadeId,
        @RequestParam(name = "categoria_id", required = false) UUID categoriaId
    ) {
        DashboardResumoResponse resumo = dashboardPainelService.obterResumo(inicio, fim, unidadeId, categoriaId);
        return ResponseEntity.ok(
            ApiResponse.sucesso(HttpStatus.OK, "Resumo do dashboard recuperado com sucesso.", resumo)
        );
    }

    @GetMapping("/volume-barras")
    @PreAuthorize(LIDERANCA_OU_GESTOR)
    @Operation(
        summary = "Série de volume e incidência para gráfico de barras (HU23)",
        description = "Agrupamento por DIARIO, SEMANAL, MENSAL, UNIDADE ou CATEGORIA. Filtra origem_dado = REAL."
    )
    public ResponseEntity<ApiResponse<VolumeBarrasResponse>> obterVolumeBarras(
        @RequestParam(required = false) Instant inicio,
        @RequestParam(required = false) Instant fim,
        @RequestParam(name = "unidade_id", required = false) UUID unidadeId,
        @RequestParam(name = "categoria_id", required = false) UUID categoriaId,
        @RequestParam(required = false, defaultValue = "DIARIO") AgrupamentoVolumeBarras agrupamento
    ) {
        VolumeBarrasResponse barras = dashboardPainelService.obterVolumeBarras(
            inicio, fim, unidadeId, categoriaId, agrupamento
        );
        return ResponseEntity.ok(
            ApiResponse.sucesso(HttpStatus.OK, "Volume de chamados recuperado com sucesso.", barras)
        );
    }

    @GetMapping("/distribuicao-prioridades")
    @PreAuthorize(LIDERANCA_OU_GESTOR)
    @Operation(
        summary = "Distribuição de prioridades ativas para gráfico de rosca (HU23)",
        description = "Retorna P1, P2, P3 e Sem Prioridade em valores absolutos e percentuais. Filtra origem_dado = REAL."
    )
    public ResponseEntity<ApiResponse<DistribuicaoPrioridadesResponse>> obterDistribuicaoPrioridades(
        @RequestParam(required = false) Instant inicio,
        @RequestParam(required = false) Instant fim,
        @RequestParam(name = "unidade_id", required = false) UUID unidadeId,
        @RequestParam(name = "categoria_id", required = false) UUID categoriaId
    ) {
        DistribuicaoPrioridadesResponse distribuicao = dashboardPainelService.obterDistribuicaoPrioridades(
            inicio, fim, unidadeId, categoriaId
        );
        return ResponseEntity.ok(
            ApiResponse.sucesso(HttpStatus.OK, "Distribuição de prioridades recuperada com sucesso.", distribuicao)
        );
    }
}
