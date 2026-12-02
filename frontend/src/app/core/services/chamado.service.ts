import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '../../../environments/environment';
import { ApiResponse } from '../../shared/models/api-response.model';
import {
  AnexoApiResponse,
  ChamadoDetalhe,
  ChamadoDetalheApiResponse,
  ChamadoRequest,
  ChamadoResponse,
  EscalonamentoRequest,
  FechamentoRequest,
  FilaChamados,
  FiltrosFila,
  MesclagemRequest,
  PrioridadeRequest,
  ResolucaoRequest,
  RegistroContatoRequest,
  RetornoFornecedorRequest,
  StatusRequest,
  TAMANHO_PAGINA_FILA,
  TotalChamadosPorResponsavel,
  TotalChamadosPorUnidade,
  VerificacaoEncerramento,
} from '../../shared/models/chamado.model';
import { mapearChamadoDetalhe } from '../../shared/utils/chamado-detalhe.mapper';

@Injectable({ providedIn: 'root' })
export class ChamadoService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/chamados`;

  /**
   * GET /chamados — fila paginada (HU14), do mais recente para o mais antigo.
   * Filtros vazios, falsos ou ausentes não são enviados.
   */
  listar(
    filtros: FiltrosFila = {},
    pagina = 0,
    tamanho = TAMANHO_PAGINA_FILA,
  ): Observable<FilaChamados> {
    let params = new HttpParams().set('page', pagina).set('size', tamanho);
    for (const status of filtros.status ?? []) {
      params = params.append('status', status);
    }
    const valores: Record<string, string | boolean | undefined> = {
      unidade_id: filtros.unidade_id,
      prioridade: filtros.prioridade,
      sem_prioridade: filtros.sem_prioridade,
      canal_origem: filtros.canal_origem,
      responsavel_id: filtros.responsavel_id,
      sem_responsavel: filtros.sem_responsavel,
      meus: filtros.meus,
      codigo: filtros.codigo?.trim(),
      ordenacao: filtros.ordenacao,
    };
    for (const [nome, valor] of Object.entries(valores)) {
      if (valor) params = params.set(nome, valor);
    }
    return this.http
      .get<ApiResponse<FilaChamados>>(this.baseUrl, { params })
      .pipe(map((res) => res.data as FilaChamados));
  }

  /**
   * GET /chamados/totais-por-unidade — chamados abertos por unidade nos últimos `dias` (HU11).
   */
  totaisPorUnidade(dias = 30): Observable<TotalChamadosPorUnidade[]> {
    const params = new HttpParams().set('dias', dias);
    return this.http
      .get<ApiResponse<TotalChamadosPorUnidade[]>>(`${this.baseUrl}/totais-por-unidade`, { params })
      .pipe(map((res) => res.data ?? []));
  }

  /** GET /chamados/totais-por-responsavel — chamados em andamento de cada analista (HU10). */
  totaisPorResponsavel(): Observable<TotalChamadosPorResponsavel[]> {
    return this.http
      .get<ApiResponse<TotalChamadosPorResponsavel[]>>(`${this.baseUrl}/totais-por-responsavel`)
      .pipe(map((res) => res.data ?? []));
  }

  /** POST /chamados — registra um chamado (HU01). */
  registrar(payload: ChamadoRequest): Observable<ChamadoResponse> {
    return this.http
      .post<ApiResponse<ChamadoResponse>>(this.baseUrl, payload)
      .pipe(map((res) => res.data as ChamadoResponse));
  }

  /**
   * GET /chamados/{id} — recupera detalhes completos do chamado com contatos,
   * status, responsável e linha do tempo cronológica convertida para o fuso local (HU02 e HU05).
   */
  buscarPorId(id: string): Observable<ChamadoDetalhe> {
    return this.http
      .get<ApiResponse<ChamadoDetalheApiResponse | ChamadoDetalhe>>(`${this.baseUrl}/${id}`)
      .pipe(map((res) => mapearChamadoDetalhe(res.data as ChamadoDetalheApiResponse | ChamadoDetalhe)));
  }

  /**
   * PATCH /chamados/{id}/responsavel — atribui ou reatribui responsável ao chamado (HU12 / HU19).
   */
  atribuirResponsavel(
    id: string,
    responsavelId: string,
    justificativa?: string | null,
    versao?: number | null,
  ): Observable<ChamadoDetalhe> {
    const payload: Record<string, unknown> = {
      responsavel_id: responsavelId,
    };
    if (justificativa && justificativa.trim()) {
      payload['justificativa'] = justificativa.trim();
    }
    if (versao !== null && versao !== undefined) {
      payload['versao'] = versao;
    }
    return this.http
      .patch<ApiResponse<ChamadoDetalheApiResponse | ChamadoDetalhe>>(
        `${this.baseUrl}/${id}/responsavel`,
        payload,
      )
      .pipe(map((res) => mapearChamadoDetalhe(res.data as ChamadoDetalheApiResponse | ChamadoDetalhe)));
  }

  /**
   * PATCH /chamados/{id}/status — atualiza o status do chamado conforme ciclo de vida (HU12).
   */
  alterarStatus(id: string, payload: StatusRequest): Observable<ChamadoDetalhe> {
    const corpoRequisicao: Record<string, unknown> = {
      status: payload.status,
    };
    if (payload.status === 'AGUARDANDO') {
      const motivo = payload.motivo_espera ?? payload.motivoEspera;
      if (motivo) {
        corpoRequisicao['motivo_espera'] = motivo;
      }
    }
    if (payload.status === 'CANCELADO') {
      const motivoCanc = payload.motivo_cancelamento ?? payload.motivoCancelamento;
      if (motivoCanc) {
        corpoRequisicao['motivo_cancelamento'] = motivoCanc;
      }
    }
    return this.http
      .patch<ApiResponse<ChamadoDetalheApiResponse | ChamadoDetalhe>>(
        `${this.baseUrl}/${id}/status`,
        corpoRequisicao,
      )
      .pipe(map((res) => mapearChamadoDetalhe(res.data as ChamadoDetalheApiResponse | ChamadoDetalhe)));
  }

  /**
   * PATCH /chamados/{id}/resolucao — conclui o chamado com a solucao e causa raiz (HU06).
   */
  resolver(id: string, payload: ResolucaoRequest): Observable<ChamadoDetalhe> {
    const corpoRequisicao: Record<string, unknown> = {
      resolucao: payload.resolucao,
    };
    const causa = payload.causa_raiz ?? payload.causaRaiz;
    if (causa) {
      corpoRequisicao['causa_raiz'] = causa;
    }
    const recorrencia = payload.possivel_recorrencia ?? payload.possivelRecorrencia;
    if (recorrencia !== undefined && recorrencia !== null) {
      corpoRequisicao['possivel_recorrencia'] = recorrencia;
    }
    return this.http
      .patch<ApiResponse<ChamadoDetalheApiResponse | ChamadoDetalhe>>(
        `${this.baseUrl}/${id}/resolucao`,
        corpoRequisicao,
      )
      .pipe(map((res) => mapearChamadoDetalhe(res.data as ChamadoDetalheApiResponse | ChamadoDetalhe)));
  }

  /**
   * POST /chamados/{id}/contatos — registra nova mensagem ou interação de contato (RN16 / HU13).
   */
  registrarContato(id: string, payload: RegistroContatoRequest): Observable<ChamadoDetalhe> {
    return this.http
      .post<ApiResponse<ChamadoDetalheApiResponse | ChamadoDetalhe>>(
        `${this.baseUrl}/${id}/contatos`,
        payload,
      )
      .pipe(map((res) => mapearChamadoDetalhe(res.data as ChamadoDetalheApiResponse | ChamadoDetalhe)));
  }

  /**
   * POST /chamados/{id}/escalonamentos — envia o chamado a um fornecedor externo (HU07).
   */
  escalar(id: string, payload: EscalonamentoRequest): Observable<ChamadoDetalhe> {
    return this.http
      .post<ApiResponse<ChamadoDetalheApiResponse | ChamadoDetalhe>>(
        `${this.baseUrl}/${id}/escalonamentos`,
        payload,
      )
      .pipe(map((res) => mapearChamadoDetalhe(res.data as ChamadoDetalheApiResponse | ChamadoDetalhe)));
  }

  /**
   * PATCH /chamados/{id}/escalonamentos/{escalonamentoId}/retorno — registra o retorno do fornecedor (HU07).
   */
  registrarRetornoFornecedor(
    id: string,
    escalonamentoId: string,
    payload: RetornoFornecedorRequest,
  ): Observable<ChamadoDetalhe> {
    return this.http
      .patch<ApiResponse<ChamadoDetalheApiResponse | ChamadoDetalhe>>(
        `${this.baseUrl}/${id}/escalonamentos/${escalonamentoId}/retorno`,
        payload,
      )
      .pipe(map((res) => mapearChamadoDetalhe(res.data as ChamadoDetalheApiResponse | ChamadoDetalhe)));
  }

  /**
   * PATCH /chamados/{id}/prioridade — define prioridade via Matriz 3D (HU04).
   */
  definirPrioridade(id: string, payload: PrioridadeRequest): Observable<ChamadoDetalhe> {
    return this.http
      .patch<ApiResponse<ChamadoDetalheApiResponse | ChamadoDetalhe>>(
        `${this.baseUrl}/${id}/prioridade`,
        payload,
      )
      .pipe(map((res) => mapearChamadoDetalhe(res.data as ChamadoDetalheApiResponse | ChamadoDetalhe)));
  }

  /**
   * POST /chamados/{id}/mesclar — incorpora o chamado duplicado ({id}) no chamado principal (HU03).
   */
  mesclar(id: string, chamadoPrincipalId: string): Observable<ChamadoDetalhe> {
    const payload: MesclagemRequest = {
      chamado_principal_id: chamadoPrincipalId,
    };
    return this.http
      .post<ApiResponse<ChamadoDetalheApiResponse | ChamadoDetalhe>>(
        `${this.baseUrl}/${id}/mesclar`,
        payload,
      )
      .pipe(map((res) => mapearChamadoDetalhe(res.data as ChamadoDetalheApiResponse | ChamadoDetalhe)));
  }

  verificarEncerramento(id: string): Observable<VerificacaoEncerramento> {
    return this.http
      .get<ApiResponse<VerificacaoEncerramento>>(`${this.baseUrl}/${id}/verificacao-encerramento`)
      .pipe(map((res) => res.data as VerificacaoEncerramento));
  }

  fechar(id: string, payload: FechamentoRequest): Observable<ChamadoDetalhe> {
    return this.http
      .post<ApiResponse<ChamadoDetalheApiResponse | ChamadoDetalhe>>(`${this.baseUrl}/${id}/fechar`, payload)
      .pipe(map((res) => mapearChamadoDetalhe(res.data as ChamadoDetalheApiResponse | ChamadoDetalhe)));
  }

  /** POST /chamados/{id}/anexos — envia anexo com validação de Magic Bytes no backend (HU21). */
  uploadAnexo(chamadoId: string, arquivo: File): Observable<AnexoApiResponse> {
    const formData = new FormData();
    formData.append('arquivo', arquivo, arquivo.name);
    return this.http
      .post<ApiResponse<AnexoApiResponse>>(`${this.baseUrl}/${chamadoId}/anexos`, formData)
      .pipe(map((res) => res.data as AnexoApiResponse));
  }

  /** GET /chamados/{id}/anexos — lista metadados dos anexos sem expor binário (HU21). */
  listarAnexos(chamadoId: string): Observable<AnexoApiResponse[]> {
    return this.http
      .get<ApiResponse<AnexoApiResponse[]>>(`${this.baseUrl}/${chamadoId}/anexos`)
      .pipe(map((res) => res.data ?? []));
  }

  /** GET /anexos/{id}/conteudo — baixa/visualiza binário gravando auditoria ANEXO_VISUALIZADO (RN06/M12). */
  obterConteudoAnexo(anexoId: string): Observable<Blob> {
    return this.http.get(`${environment.apiUrl}/anexos/${anexoId}/conteudo`, {
      responseType: 'blob',
    });
  }
}
