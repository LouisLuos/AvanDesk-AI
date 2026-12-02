import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '../../../environments/environment';
import { ApiResponse } from '../../shared/models/api-response.model';
import { ChamadoResponse } from '../../shared/models/chamado.model';
import {
  MensagemPortalApiResponse,
  SolicitanteChamadoDetalhe,
  SolicitanteChamadoRequest,
  SolicitanteListaChamados,
  SolicitanteOpcoes,
} from '../../shared/models/solicitante-chamado.model';

@Injectable({ providedIn: 'root' })
export class SolicitanteChamadoService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/solicitante`;

  obterOpcoes(): Observable<SolicitanteOpcoes> {
    return this.http
      .get<ApiResponse<SolicitanteOpcoes>>(`${this.baseUrl}/opcoes`)
      .pipe(map((res) => res.data as SolicitanteOpcoes));
  }

  listarMeusChamados(pagina = 0, tamanho = 20): Observable<SolicitanteListaChamados> {
    const params = new HttpParams().set('page', pagina).set('size', tamanho);
    return this.http
      .get<ApiResponse<SolicitanteListaChamados>>(`${this.baseUrl}/chamados`, { params })
      .pipe(map((res) => res.data as SolicitanteListaChamados));
  }

  abrirChamado(payload: SolicitanteChamadoRequest): Observable<ChamadoResponse> {
    return this.http
      .post<ApiResponse<ChamadoResponse>>(`${this.baseUrl}/chamados`, payload)
      .pipe(map((res) => res.data as ChamadoResponse));
  }

  detalharMeuChamado(id: string): Observable<SolicitanteChamadoDetalhe> {
    return this.http
      .get<ApiResponse<SolicitanteChamadoDetalhe>>(`${this.baseUrl}/chamados/${id}`)
      .pipe(map((res) => res.data as SolicitanteChamadoDetalhe));
  }

  listarMensagens(id: string): Observable<MensagemPortalApiResponse[]> {
    return this.http
      .get<ApiResponse<MensagemPortalApiResponse[]>>(`${this.baseUrl}/chamados/${id}/mensagens`)
      .pipe(map((res) => res.data ?? []));
  }

  enviarMensagem(id: string, conteudo: string): Observable<SolicitanteChamadoDetalhe> {
    return this.http
      .post<ApiResponse<SolicitanteChamadoDetalhe>>(`${this.baseUrl}/chamados/${id}/mensagens`, {
        conteudo,
      })
      .pipe(map((res) => res.data as SolicitanteChamadoDetalhe));
  }

  confirmarResolucao(id: string): Observable<SolicitanteChamadoDetalhe> {
    return this.http
      .post<ApiResponse<SolicitanteChamadoDetalhe>>(
        `${this.baseUrl}/chamados/${id}/confirmar-resolucao`,
        {},
      )
      .pipe(map((res) => res.data as SolicitanteChamadoDetalhe));
  }
}
