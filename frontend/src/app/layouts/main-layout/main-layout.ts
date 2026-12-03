import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import { MODO_SIMULADO } from '../../core/config/modo-simulado';
import {
  PERFIS_ADMINISTRACAO,
  PERFIS_EQUIPE,
  PERFIL_GESTOR_UNIDADE,
} from '../../core/config/perfis';
import { AuthService } from '../../core/services/auth.service';
import { ToastService } from '../../core/services/toast.service';
import { ToastContainer } from '../../shared/components/toast-container/toast-container';

const ROTULOS_PERFIL: Record<string, string> = {
  ANALISTA_SUPORTE: 'Analista de suporte',
  LIDERANCA_TI: 'Liderança de TI',
  GESTOR_UNIDADE: 'Gestor de unidade',
};

@Component({
  selector: 'app-main-layout',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, ToastContainer],
  templateUrl: './main-layout.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MainLayout {
  private readonly router = inject(Router);
  private readonly authService = inject(AuthService);
  private readonly toast = inject(ToastService);

  protected readonly modoSimulado = inject(MODO_SIMULADO);
  protected readonly buscaGlobal = signal('');

  constructor() {
    this.router.events
      .pipe(
        filter((evento): evento is NavigationEnd => evento instanceof NavigationEnd),
        takeUntilDestroyed(),
      )
      .subscribe(() => {
        const arvore = this.router.parseUrl(this.router.url);
        this.buscaGlobal.set((arvore.queryParams['busca'] as string) ?? '');
      });
  }
  protected readonly usuario = computed(() => {
    const autenticado = this.authService.usuario();
    if (!autenticado) {
      return null;
    }
    return {
      ...autenticado,
      perfil: ROTULOS_PERFIL[autenticado.perfil] ?? autenticado.perfil,
    };
  });

  /** Contexto da unidade fixado no topo para Gestor de Unidade (HU20). */
  protected readonly rotuloUnidadeGestor = computed(() => {
    const autenticado = this.authService.usuario();
    if (!autenticado || autenticado.perfil !== PERFIL_GESTOR_UNIDADE) {
      return null;
    }
    const unidades = autenticado.unidades ?? [];
    if (unidades.length === 0) return null;
    return unidades[0].nome;
  });

  /** Exibe apenas os itens de navegação autorizados para o perfil logado. */
  protected readonly menu = computed(() => {
    const perfil = this.authService.usuario()?.perfil;
    const veFila = this.modoSimulado || (!!perfil && PERFIS_EQUIPE.includes(perfil));
    const vePainelUnidade = !this.modoSimulado && perfil === PERFIL_GESTOR_UNIDADE;
    const veAdministracao = this.modoSimulado || (!!perfil && PERFIS_ADMINISTRACAO.includes(perfil));
    return [
      ...(veFila ? [{ rotulo: 'Fila de Chamados', rota: '/chamados', id: 'nav-fila-chamados' }] : []),
      ...(vePainelUnidade ? [{ rotulo: 'Painel da Unidade', rota: '/admin/painel', id: 'nav-painel-unidade' }] : []),
      ...(veAdministracao ? [{ rotulo: 'Administração', rota: '/admin', id: 'nav-administracao' }] : []),
    ];
  });

  protected get iniciais(): string {
    const nome = this.usuario()?.nome;
    if (!nome) return '';
    return nome
      .split(' ')
      .filter(Boolean)
      .map((p: string) => p[0])
      .slice(0, 2)
      .join('')
      .toUpperCase();
  }

  protected aoDigitarBuscaGlobal(valor: string): void {
    this.buscaGlobal.set(valor);
    if (!valor.trim() && this.router.url.startsWith('/chamados')) {
      const arvore = this.router.parseUrl(this.router.url);
      if (arvore.queryParams['busca'] !== undefined) {
        void this.router
          .navigate(['/chamados'], { queryParams: { busca: null }, queryParamsHandling: 'merge' })
          .catch(() => false);
      }
    }
  }

  protected buscar(evento: Event, campo: HTMLInputElement): void {
    const teclado = evento as KeyboardEvent;
    if (teclado.isComposing || teclado.keyCode === 229) return;
    const termo = campo.value.trim();
    this.buscaGlobal.set(termo);
    void this.router.navigate(['/chamados'], { queryParams: { busca: termo || null } }).catch(() => false);
  }

  protected logout(): void {
    this.authService.logout();
    this.toast.info('Sessão encerrada com sucesso.');
  }
}
