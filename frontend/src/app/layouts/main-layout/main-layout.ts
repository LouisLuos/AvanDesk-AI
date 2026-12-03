import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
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

  /** Contexto fixado no topo para o Gestor de Unidade (HU20 / T20.3). */
  protected readonly rotuloUnidadeGestor = computed(() => {
    const autenticado = this.authService.usuario();
    if (!autenticado || autenticado.perfil !== PERFIL_GESTOR_UNIDADE) {
      return null;
    }
    const unidades = autenticado.unidades ?? [];
    if (unidades.length === 0) return null;
    if (unidades.length === 1) return unidades[0].nome;
    return `${unidades[0].nome} (+${unidades.length - 1})`;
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

  protected buscar(evento: Event, campo: HTMLInputElement): void {
    const teclado = evento as KeyboardEvent;
    if (teclado.isComposing || teclado.keyCode === 229) return;
    const termo = campo.value.trim();
    this.router.navigate(['/chamados'], { queryParams: { busca: termo || null } });
  }

  protected logout(): void {
    this.authService.logout();
    this.toast.info('Sessão encerrada com sucesso.');
  }
}
