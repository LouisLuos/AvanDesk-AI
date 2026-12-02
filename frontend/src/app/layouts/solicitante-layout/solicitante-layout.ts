import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { ToastService } from '../../core/services/toast.service';
import { ToastContainer } from '../../shared/components/toast-container/toast-container';

@Component({
  selector: 'app-solicitante-layout',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, ToastContainer],
  template: `
    <div class="min-h-screen bg-[#f4f5f8] text-[#14161b]">
      <header class="sticky top-0 z-30 border-b border-[#e2e5ec] bg-white shadow-2xs">
        <div class="mx-auto flex max-w-5xl flex-wrap items-center justify-between gap-3 px-4 py-3 sm:px-6">
          <div class="flex items-center gap-6">
            <a routerLink="/solicitante/chamados" class="flex items-center gap-2.5">
              <img src="/nexo.svg" alt="Nexo" class="h-6 w-auto" />
              <span class="hidden rounded-md bg-[#eef2ff] px-2 py-0.5 text-[11px] font-bold text-[#2d5bff] sm:inline">
                Portal do Solicitante
              </span>
            </a>

            <nav class="flex items-center gap-1" aria-label="Navegação do solicitante">
              <a
                routerLink="/solicitante/chamados"
                [routerLinkActiveOptions]="{ exact: true }"
                routerLinkActive="bg-[#e8edff] text-[#1e3fcc] font-semibold"
                id="nav-meus-chamados"
                class="rounded-lg px-3 py-1.5 text-xs font-medium text-[#4b5563] transition hover:bg-[#f4f5f8] hover:text-[#14161b]"
              >
                Meus Chamados
              </a>
              <a
                routerLink="/solicitante/chamados/novo"
                routerLinkActive="bg-[#e8edff] text-[#1e3fcc] font-semibold"
                id="nav-abrir-chamado"
                class="rounded-lg px-3 py-1.5 text-xs font-medium text-[#4b5563] transition hover:bg-[#f4f5f8] hover:text-[#14161b]"
              >
                Abrir Chamado
              </a>
            </nav>
          </div>

          <div class="flex items-center gap-3">
            @if (usuario(); as user) {
              <div class="hidden text-right sm:block">
                <p class="text-xs font-semibold text-[#14161b]">{{ user.nome }}</p>
                <p class="text-[11px] text-[#6b7280]">{{ user.email }}</p>
              </div>
              <div
                class="flex h-8 w-8 items-center justify-center rounded-full bg-[#2d5bff]/10 text-xs font-bold text-[#2d5bff]"
                aria-hidden="true"
              >
                {{ iniciais() }}
              </div>
            }

            <button
              type="button"
              id="btn-sair-solicitante"
              (click)="sair()"
              class="rounded-lg border border-[#e2e5ec] bg-white px-3 py-1.5 text-xs font-semibold text-[#363b47] transition hover:bg-[#f8f9fc]"
            >
              Sair
            </button>
          </div>
        </div>
      </header>

      <main class="mx-auto max-w-5xl px-4 py-6 sm:px-6">
        <router-outlet />
      </main>

      <app-toast-container />
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SolicitanteLayout {
  private readonly authService = inject(AuthService);
  private readonly toast = inject(ToastService);

  protected readonly usuario = this.authService.usuario;

  protected readonly iniciais = computed(() => {
    const nome = this.usuario()?.nome;
    if (!nome) return 'US';
    return nome
      .split(' ')
      .filter(Boolean)
      .map((p) => p[0])
      .slice(0, 2)
      .join('')
      .toUpperCase();
  });

  protected sair(): void {
    this.authService.logout();
    this.toast.info('Sessão encerrada com sucesso.');
  }
}
