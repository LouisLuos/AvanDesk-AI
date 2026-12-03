export interface GestorUnidade {
  id: string;
  nome: string;
  email: string;
  ativo: boolean;
  unidade: { id: string; nome: string } | null;
  criado_em: string;
}

export interface GestorUnidadeRequest {
  nome: string;
  email: string;
  unidade_id: string;
}

export interface GestorUnidadeCadastrado {
  gestor: GestorUnidade;
  senha_temporaria: string;
}
