import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '../../../environments/environment';
import { ApiResponse } from '../../shared/models/api-response.model';
import {
  AgrupamentoVolumeBarras,
  DashboardMetricas,
  DashboardResumoHu23,
  DistribuicaoPrioridadesHu23,
  VolumeBarrasHu23,
} from '../../shared/models/dashboard.model';

export interface FiltrosDashboard {
  inicio?: string;
  fim?: string;
  unidade_id?: string;
  categoria_id?: string;
}

export interface FiltrosVolumeBarras extends FiltrosDashboard {
  agrupamento?: AgrupamentoVolumeBarras;
}

@Injectable({ providedIn: 'root' })
export class DashboardService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/dashboard`;

  /** GET /dashboard/metricas — indicadores executivos de SLA e alertas da Seção 9.7 (HU08). */
  obterMetricas(filtros: FiltrosDashboard = {}): Observable<DashboardMetricas> {
    const params = this.construirParams(filtros);

    return this.http
      .get<ApiResponse<DashboardMetricas>>(`${this.baseUrl}/metricas`, { params })
      .pipe(map((res) => res.data as DashboardMetricas));
  }

  /** GET /dashboard/resumo — KPIs do topo e SLA para Liderança e Gestor de Unidade (HU23). */
  obterResumo(filtros: FiltrosDashboard = {}): Observable<DashboardResumoHu23> {
    const params = this.construirParams(filtros);

    return this.http
      .get<ApiResponse<DashboardResumoHu23>>(`${this.baseUrl}/resumo`, { params })
      .pipe(map((res) => res.data as DashboardResumoHu23));
  }

  /** GET /dashboard/volume-barras — série de volume e incidência para o gráfico de barras (HU23). */
  obterVolumeBarras(filtros: FiltrosVolumeBarras = {}): Observable<VolumeBarrasHu23> {
    let params = this.construirParams(filtros);
    if (filtros.agrupamento) {
      params = params.set('agrupamento', filtros.agrupamento);
    }

    return this.http
      .get<ApiResponse<VolumeBarrasHu23>>(`${this.baseUrl}/volume-barras`, { params })
      .pipe(map((res) => res.data as VolumeBarrasHu23));
  }

  /** GET /dashboard/distribuicao-prioridades — dados do gráfico de rosca (HU23). */
  obterDistribuicaoPrioridades(
    filtros: FiltrosDashboard = {},
  ): Observable<DistribuicaoPrioridadesHu23> {
    const params = this.construirParams(filtros);

    return this.http
      .get<ApiResponse<DistribuicaoPrioridadesHu23>>(`${this.baseUrl}/distribuicao-prioridades`, {
        params,
      })
      .pipe(map((res) => res.data as DistribuicaoPrioridadesHu23));
  }

  private construirParams(filtros: FiltrosDashboard): HttpParams {
    let params = new HttpParams();
    if (filtros.inicio) params = params.set('inicio', filtros.inicio);
    if (filtros.fim) params = params.set('fim', filtros.fim);
    if (filtros.unidade_id) params = params.set('unidade_id', filtros.unidade_id);
    if (filtros.categoria_id) params = params.set('categoria_id', filtros.categoria_id);
    return params;
  }
}
