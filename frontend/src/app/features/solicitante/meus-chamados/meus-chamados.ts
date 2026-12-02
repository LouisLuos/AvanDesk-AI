import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { SolicitanteChamadoService } from '../../../core/services/solicitante-chamado.service';
import { StatusChamado } from '../../../shared/models/chamado.model';
import { SolicitanteChamadoResumo } from '../../../shared/models/solicitante-chamado.model';
import { formatarDataHoraLocal } from '../../../shared/utils/chamado-detalhe.mapper';

type FiltroRapido = 'TODOS' | 'AGUARDANDO_VOCE' | 'EM_ANDAMENTO' | 'RESOLVIDOS' | 'ENCERRADOS';

@Component({
  selector: 'app-meus-chamados',
  imports: [RouterLink],
  templateUrl: './meus-chamados.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MeusChamados implements OnInit {
  private readonly solicitanteService = inject(SolicitanteChamadoService);

  protected readonly carregando = signal(true);
  protected readonly erro = signal<string | null>(null);
  protected readonly itens = signal<SolicitanteChamadoResumo[]>([]);
  protected readonly busca = signal('');
  protected readonly filtroRapido = signal<FiltroRapido>('TODOS');
  protected readonly pagina = signal(0);
  protected readonly totalPaginas = signal(0);
  protected readonly totalItens = signal(0);

  protected readonly chamadosFiltrados = computed(() => {
    const termo = this.busca().trim().toLowerCase();
    const filtro = this.filtroRapido();

    return this.itens().filter((item) => {
      const bateFiltro =
        filtro === 'TODOS' ||
        (filtro === 'AGUARDANDO_VOCE' &&
          ((item.status === 'AGUARDANDO' && item.motivo_espera === 'SOLICITANTE') ||
            item.status === 'RESOLVIDO')) ||
        (filtro === 'EM_ANDAMENTO' &&
          ['ABERTO', 'EM_TRIAGEM', 'EM_ATENDIMENTO', 'AGUARDANDO', 'REABERTO'].includes(item.status)) ||
        (filtro === 'RESOLVIDOS' && item.status === 'RESOLVIDO') ||
        (filtro === 'ENCERRADOS' && ['FECHADO', 'CANCELADO', 'MESCLADO'].includes(item.status));

      if (!bateFiltro) return false;
      if (!termo) return true;

      return (
        item.codigo.toLowerCase().includes(termo) ||
        item.titulo.toLowerCase().includes(termo) ||
        (item.categoria?.nome.toLowerCase().includes(termo) ?? false)
      );
    });
  });

  ngOnInit(): void {
    this.carregar(0);
  }

  protected carregar(pagina = this.pagina()): void {
    this.carregando.set(true);
    this.erro.set(null);

    this.solicitanteService
      .listarMeusChamados(pagina, 20)
      .pipe(finalize(() => this.carregando.set(false)))
      .subscribe({
        next: (resp) => {
          this.itens.set(resp.itens ?? []);
          this.pagina.set(resp.pagina ?? 0);
          this.totalPaginas.set(resp.total_paginas ?? 0);
          this.totalItens.set(resp.total_itens ?? 0);
        },
        error: () => {
          this.erro.set('Não foi possível carregar seus chamados. Tente novamente.');
        },
      });
  }

  protected precisaSuaAcao(item: SolicitanteChamadoResumo): boolean {
    return (
      (item.status === 'AGUARDANDO' && item.motivo_espera === 'SOLICITANTE') ||
      item.status === 'RESOLVIDO'
    );
  }

  protected formatarData(iso: string): string {
    return formatarDataHoraLocal(iso);
  }

  protected rotuloStatus(status: StatusChamado): string {
    const mapa: Record<StatusChamado, string> = {
      ABERTO: 'Aberto',
      EM_TRIAGEM: 'Em Triagem',
      EM_ATENDIMENTO: 'Em Atendimento',
      AGUARDANDO: 'Aguardando',
      RESOLVIDO: 'Resolvido',
      REABERTO: 'Reaberto',
      FECHADO: 'Fechado',
      CANCELADO: 'Cancelado',
      MESCLADO: 'Mesclado',
    };
    return mapa[status] ?? status;
  }

  protected estiloStatus(status: StatusChamado): string {
    const estilos: Record<StatusChamado, string> = {
      ABERTO: 'bg-[#ff6a3d]/10 text-[#ff6a3d]',
      EM_TRIAGEM: 'bg-[#14b8a6]/10 text-[#0f766e]',
      EM_ATENDIMENTO: 'bg-[#0ea5e9]/10 text-[#0369a1]',
      AGUARDANDO: 'bg-[#f59e0b]/15 text-[#b45309]',
      RESOLVIDO: 'bg-[#22c55e]/15 text-[#15803d]',
      REABERTO: 'bg-[#e5484d]/10 text-[#b91c1c]',
      FECHADO: 'bg-[#64748b]/15 text-[#475569]',
      CANCELADO: 'bg-[#94a3b8]/15 text-[#64748b]',
      MESCLADO: 'bg-[#8b5cf6]/10 text-[#6d28d9]',
    };
    return estilos[status] ?? 'bg-[#e2e5ec] text-[#363b47]';
  }
}
