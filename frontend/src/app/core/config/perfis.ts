export const PERFIL_SOLICITANTE = 'SOLICITANTE';
export const PERFIL_GESTOR_UNIDADE = 'GESTOR_UNIDADE';

export const PERFIS_ADMINISTRACAO: readonly string[] = ['LIDERANCA_TI'];
export const PERFIS_PAINEL_ADMIN: readonly string[] = ['LIDERANCA_TI', PERFIL_GESTOR_UNIDADE];
export const PERFIS_OPERACAO_TECNICA: readonly string[] = ['ANALISTA_SUPORTE', 'LIDERANCA_TI', 'ADMIN'];
export const PERFIS_EQUIPE: readonly string[] = [
  'ANALISTA_SUPORTE',
  'LIDERANCA_TI',
  'ADMIN',
  PERFIL_GESTOR_UNIDADE,
];
export const PERFIS_AREA_INTERNA: readonly string[] = [
  'ANALISTA_SUPORTE',
  'LIDERANCA_TI',
  PERFIL_GESTOR_UNIDADE,
  'ADMIN',
];

export function paginaInicialDoPerfil(perfil: string | null | undefined): string {
  if (perfil === PERFIL_SOLICITANTE) {
    return '/solicitante';
  }
  if (perfil === PERFIL_GESTOR_UNIDADE) {
    return '/admin/painel';
  }
  return '/chamados';
}
