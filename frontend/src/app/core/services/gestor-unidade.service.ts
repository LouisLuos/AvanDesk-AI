import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '../../../environments/environment';
import { ApiResponse } from '../../shared/models/api-response.model';
import {
  GestorUnidade,
  GestorUnidadeCadastrado,
  GestorUnidadeRequest,
} from '../../shared/models/gestor-unidade.model';

@Injectable({ providedIn: 'root' })
export class GestorUnidadeService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/gestores-unidade`;

  listar(ativo?: boolean): Observable<GestorUnidade[]> {
    let params = new HttpParams();
    if (ativo !== undefined) {
      params = params.set('ativo', ativo);
    }
    return this.http
      .get<ApiResponse<GestorUnidade[]>>(this.baseUrl, { params })
      .pipe(map((res) => res.data ?? []));
  }

  cadastrar(payload: GestorUnidadeRequest): Observable<GestorUnidadeCadastrado> {
    return this.http
      .post<ApiResponse<GestorUnidadeCadastrado>>(this.baseUrl, payload)
      .pipe(map((res) => res.data as GestorUnidadeCadastrado));
  }

  editar(id: string, payload: GestorUnidadeRequest): Observable<GestorUnidade> {
    return this.http
      .put<ApiResponse<GestorUnidade>>(`${this.baseUrl}/${id}`, payload)
      .pipe(map((res) => res.data as GestorUnidade));
  }

  desativar(id: string): Observable<GestorUnidade> {
    return this.http
      .patch<ApiResponse<GestorUnidade>>(`${this.baseUrl}/${id}/desativar`, {})
      .pipe(map((res) => res.data as GestorUnidade));
  }

  reativar(id: string): Observable<GestorUnidade> {
    return this.http
      .patch<ApiResponse<GestorUnidade>>(`${this.baseUrl}/${id}/reativar`, {})
      .pipe(map((res) => res.data as GestorUnidade));
  }
}
