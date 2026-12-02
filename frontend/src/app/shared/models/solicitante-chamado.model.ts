import {
  CanalOrigem,
  DirecaoContato,
  ItemLista,
  MotivoEspera,
  StatusChamado,
} from './chamado.model';

export interface MensagemPortalApiResponse {
  id: string;
  canal: CanalOrigem;
  direcao: DirecaoContato;
  conteudo: string;
  ocorrido_em: string;
  autor_nome: string;
}

export interface SolicitanteChamadoResumo {
  id: string;
  codigo: string;
  titulo: string;
  unidade: { id: string; nome: string };
  categoria: ItemLista | null;
  status: StatusChamado;
  motivo_espera?: MotivoEspera | null;
  responsavel_nome?: string | null;
  aberto_em: string;
  resolvido_em?: string | null;
  atualizado_em: string;
}

export interface SolicitanteListaChamados {
  itens: SolicitanteChamadoResumo[];
  pagina: number;
  tamanho: number;
  total_itens: number;
  total_paginas: number;
}

export interface SolicitanteChamadoDetalhe {
  id: string;
  codigo: string;
  status: StatusChamado;
  motivo_espera?: MotivoEspera | null;
  descricao: string;
  unidade: { id: string; nome: string };
  categoria: ItemLista | null;
  sistema_equipamento?: ItemLista | null;
  responsavel_nome?: string | null;
  aberto_em: string;
  resolvido_em?: string | null;
  fechado_em?: string | null;
  resolucao?: string | null;
  pode_reabrir_ou_confirmar: boolean;
  mensagens: MensagemPortalApiResponse[];
}

export interface SolicitanteOpcoes {
  unidade_padrao_id?: string | null;
  unidades: Array<{ id: string; nome: string }>;
  categorias: ItemLista[];
  sistemas_equipamentos: ItemLista[];
}

export interface SolicitanteChamadoRequest {
  unidade_id?: string;
  descricao: string;
  categoria_id: string;
  sistema_equipamento_id?: string;
}
