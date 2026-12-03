import { Routes } from '@angular/router';
import {
  PERFIL_SOLICITANTE,
  PERFIS_ADMINISTRACAO,
  PERFIS_AREA_INTERNA,
  PERFIS_EQUIPE,
  PERFIS_OPERACAO_TECNICA,
  PERFIS_PAINEL_ADMIN,
} from './core/config/perfis';
import { authGuard } from './core/guards/auth.guard';
import { perfilGuard } from './core/guards/perfil.guard';

export const routes: Routes = [
  {
    path: 'login',
    title: 'Entrar na plataforma | Nexo',
    loadComponent: () =>
      import('./features/auth/login/login').then((m) => m.Login),
  },
  {
    path: 'esqueci-senha',
    title: 'Recuperar senha | Nexo',
    loadComponent: () =>
      import('./features/auth/esqueci-senha/esqueci-senha').then((m) => m.EsqueciSenha),
  },
  {
    path: 'redefinir-senha',
    title: 'Redefinir senha | Nexo',
    loadComponent: () =>
      import('./features/auth/redefinir-senha/redefinir-senha').then((m) => m.RedefinirSenha),
  },
  {
    path: 'cadastro',
    title: 'Criar conta | Nexo',
    loadComponent: () => import('./features/conta/cadastro/cadastro').then((m) => m.Cadastro),
  },
  {
    path: 'verifique-seu-email',
    title: 'Verifique o seu e-mail | Nexo',
    loadComponent: () =>
      import('./features/conta/verifique-email/verifique-email').then((m) => m.VerifiqueEmail),
  },
  {
    path: 'verificar-email',
    title: 'Confirmar e-mail | Nexo',
    loadComponent: () =>
      import('./features/conta/confirmar-email/confirmar-email').then((m) => m.ConfirmarEmail),
  },
  {
    path: 'solicitante',
    canActivate: [authGuard, perfilGuard([PERFIL_SOLICITANTE])],
    loadComponent: () =>
      import('./layouts/solicitante-layout/solicitante-layout').then((m) => m.SolicitanteLayout),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'chamados' },
      {
        path: 'chamados',
        pathMatch: 'full',
        title: 'Meus Chamados | Nexo',
        loadComponent: () =>
          import('./features/solicitante/meus-chamados/meus-chamados').then((m) => m.MeusChamados),
      },
      {
        path: 'chamados/novo',
        title: 'Abrir Chamado | Nexo',
        loadComponent: () =>
          import('./features/solicitante/novo-chamado/solicitante-novo-chamado').then(
            (m) => m.SolicitanteNovoChamado,
          ),
      },
      {
        path: 'chamados/:id',
        title: 'Conversa do Chamado | Nexo',
        loadComponent: () =>
          import('./features/solicitante/detalhe-chamado/solicitante-detalhe-chamado').then(
            (m) => m.SolicitanteDetalheChamado,
          ),
      },
    ],
  },
  {
    path: '',
    canActivate: [authGuard, perfilGuard(PERFIS_AREA_INTERNA)],
    loadComponent: () =>
      import('./layouts/main-layout/main-layout').then((m) => m.MainLayout),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'chamados' },
      {
        path: 'chamados',
        pathMatch: 'full',
        canActivate: [perfilGuard(PERFIS_EQUIPE)],
        title: 'Fila de Chamados | Nexo',
        loadComponent: () =>
          import('./features/chamados/fila-chamados/fila-chamados').then((m) => m.FilaChamados),
      },
      {
        path: 'chamados/novo',
        canActivate: [perfilGuard(PERFIS_OPERACAO_TECNICA)],
        title: 'Registrar chamado | Nexo',
        loadComponent: () =>
          import('./features/chamados/novo-chamado/novo-chamado').then((m) => m.NovoChamado),
      },
      {
        path: 'chamados/:id',
        canActivate: [perfilGuard(PERFIS_EQUIPE)],
        title: 'Detalhes do Chamado | Nexo',
        loadComponent: () =>
          import('./features/chamados/detalhe-chamado/detalhe-chamado').then((m) => m.DetalheChamado),
      },
      {
        path: 'admin',
        canActivate: [perfilGuard(PERFIS_PAINEL_ADMIN)],
        children: [
          {
            // Abas da administração, no outlet de largura total do MainLayout.
            path: '',
            outlet: 'subnav',
            loadComponent: () => import('./layouts/admin-nav/admin-nav').then((m) => m.AdminNav),
          },
          { path: '', pathMatch: 'full', redirectTo: 'painel' },
          {
            path: 'painel',
            title: 'Painel da Administração | Nexo',
            loadComponent: () =>
              import('./features/dashboard/painel-administracao/painel-administracao').then(
                (m) => m.PainelAdministracao,
              ),
          },
          {
            path: 'unidades',
            canActivate: [perfilGuard(PERFIS_ADMINISTRACAO)],
            title: 'Unidades | Nexo',
            loadComponent: () =>
              import('./features/admin/unidades/unidades').then((m) => m.Unidades),
          },
          {
            path: 'analistas',
            canActivate: [perfilGuard(PERFIS_ADMINISTRACAO)],
            title: 'Analistas | Nexo',
            loadComponent: () =>
              import('./features/admin/analistas/analistas').then((m) => m.Analistas),
          },
        ],
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
