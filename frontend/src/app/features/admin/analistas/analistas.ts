import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { catchError, finalize, forkJoin, map, of } from 'rxjs';
import { AnalistaService } from '../../../core/services/analista.service';
import { ChamadoService } from '../../../core/services/chamado.service';
import { GestorUnidadeService } from '../../../core/services/gestor-unidade.service';
import { ToastService } from '../../../core/services/toast.service';
import { UnidadeService } from '../../../core/services/unidade.service';
import {
  CustomDropdown,
  OpcaoDropdown,
} from '../../../shared/components/custom-dropdown/custom-dropdown';
import { Modal } from '../../../shared/components/modal/modal';
import { Analista, AnalistaRequest } from '../../../shared/models/analista.model';
import { GestorUnidade } from '../../../shared/models/gestor-unidade.model';
import { Unidade } from '../../../shared/models/unidade.model';
import { extrairMensagensErro } from '../../../shared/utils/api-error';
import { ESTILO_SELO_NEUTRO, ESTILO_SELO_POSITIVO, classeCampo } from '../../../shared/utils/estilos';
import { iniciais } from '../../../shared/utils/iniciais';

type FiltroSituacao = '' | 'ATIVOS' | 'INATIVOS';
type FiltroPerfil = '' | 'ANALISTA_SUPORTE' | 'GESTOR_UNIDADE';
type PerfilMembro = 'ANALISTA_SUPORTE' | 'GESTOR_UNIDADE';
type CampoTexto = 'nome' | 'email' | 'unidadeId';

export interface MembroEquipe {
  id: string;
  nome: string;
  email: string;
  ativo: boolean;
  criado_em: string;
  perfil: PerfilMembro;
  unidade: { id: string; nome: string } | null;
}

/** Senha temporária do último cadastro, exibida uma única vez no modal. */
interface SenhaGerada {
  nome: string;
  perfil: PerfilMembro;
  senha: string;
}

@Component({
  selector: 'app-analistas',
  imports: [ReactiveFormsModule, Modal, CustomDropdown],
  templateUrl: './analistas.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Analistas implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly analistaService = inject(AnalistaService);
  private readonly gestorService = inject(GestorUnidadeService);
  private readonly unidadeService = inject(UnidadeService);
  private readonly chamadoService = inject(ChamadoService);
  private readonly toast = inject(ToastService);

  protected readonly linhasEsqueleto = [1, 2, 3, 4, 5];
  protected readonly opcoesSituacao: OpcaoDropdown[] = [
    { valor: 'ATIVOS', rotulo: 'Ativos' },
    { valor: 'INATIVOS', rotulo: 'Inativos' },
  ];
  protected readonly opcoesPerfil: OpcaoDropdown[] = [
    { valor: 'ANALISTA_SUPORTE', rotulo: 'Analistas de suporte' },
    { valor: 'GESTOR_UNIDADE', rotulo: 'Gestores de unidade' },
  ];
  protected readonly estiloAtivo = ESTILO_SELO_POSITIVO;
  protected readonly estiloInativo = ESTILO_SELO_NEUTRO;
  protected readonly iniciais = iniciais;

  // Listagem unificada (Analistas + Gestores de Unidade)
  protected readonly analistas = signal<Analista[]>([]);
  protected readonly gestores = signal<GestorUnidade[]>([]);
  protected readonly unidadesAtivas = signal<Unidade[]>([]);
  /** Chamados em andamento por analista; nulo quando a contagem não está disponível. */
  protected readonly chamadosPorAnalista = signal<ReadonlyMap<string, number> | null>(null);
  protected readonly carregando = signal(true);
  protected readonly erroCarregamento = signal(false);
  protected readonly busca = signal('');
  protected readonly filtroSituacao = signal<FiltroSituacao>('');
  protected readonly filtroPerfil = signal<FiltroPerfil>('');

  protected readonly membros = computed<MembroEquipe[]>(() => [
    ...this.analistas().map((a) => ({
      ...a,
      perfil: 'ANALISTA_SUPORTE' as const,
      unidade: null,
    })),
    ...this.gestores().map((g) => ({
      ...g,
      perfil: 'GESTOR_UNIDADE' as const,
    })),
  ]);

  /** Ativos primeiro, depois por nome. */
  protected readonly analistasFiltrados = computed(() => {
    const termo = normalizar(this.busca());
    const situacao = this.filtroSituacao();
    const perfil = this.filtroPerfil();
    return this.membros()
      .filter((m) => !situacao || (situacao === 'ATIVOS') === m.ativo)
      .filter((m) => !perfil || m.perfil === perfil)
      .filter(
        (m) =>
          !termo ||
          [m.nome, m.email, m.unidade?.nome ?? ''].some((t) => normalizar(t).includes(termo)),
      )
      .sort((a, b) => Number(b.ativo) - Number(a.ativo) || a.nome.localeCompare(b.nome, 'pt-BR'));
  });

  // Formulário (cadastro/edição)
  protected readonly modalFormAberto = signal(false);
  protected readonly analistaEmEdicao = signal<MembroEquipe | null>(null);
  protected readonly perfilSelecionado = signal<PerfilMembro>('ANALISTA_SUPORTE');
  protected readonly salvando = signal(false);
  protected readonly errosForm = signal<string[]>([]);
  protected readonly senhaGerada = signal<SenhaGerada | null>(null);

  protected readonly tituloModal = computed(() => {
    if (this.senhaGerada()) return 'Cadastro concluído';
    const edicao = this.analistaEmEdicao();
    if (edicao) {
      return edicao.perfil === 'GESTOR_UNIDADE' ? 'Editar gestor de unidade' : 'Editar analista';
    }
    return this.perfilSelecionado() === 'GESTOR_UNIDADE' ? 'Novo gestor de unidade' : 'Novo analista';
  });

  protected readonly subtituloModal = computed(() => {
    const gerada = this.senhaGerada();
    if (gerada) return `Repasse a senha temporária de ${gerada.nome}. Ela não aparece de novo.`;
    if (this.analistaEmEdicao()) {
      return this.perfilSelecionado() === 'GESTOR_UNIDADE'
        ? 'O gestor visualiza exclusivamente as métricas da unidade vinculada.'
        : 'Mudar o e-mail também muda o login do analista.';
    }
    return this.perfilSelecionado() === 'GESTOR_UNIDADE'
      ? 'Gestores acompanham o painel de métricas e SLA da própria unidade.'
      : 'Analistas ativos podem assumir e atender chamados.';
  });

  protected readonly form = this.fb.nonNullable.group({
    nome: ['', [Validators.required, Validators.maxLength(120)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(254)]],
    unidadeId: [''],
  });

  // Desativação e reativação
  protected readonly analistaParaDesativar = signal<MembroEquipe | null>(null);
  protected readonly alterandoSituacao = signal(false);

  ngOnInit(): void {
    this.carregar();
  }

  protected carregar(): void {
    this.carregando.set(true);
    this.erroCarregamento.set(false);
    forkJoin({
      analistas: this.analistaService.listar(),
      gestores: this.gestorService.listar().pipe(catchError(() => of([] as GestorUnidade[]))),
      unidades: this.unidadeService.listarAtivas().pipe(catchError(() => of([] as Unidade[]))),
      totais: this.chamadoService.totaisPorResponsavel().pipe(
        map((totais) => new Map(totais.map((t) => [t.responsavel_id, t.total]))),
        catchError(() => of(null)),
      ),
    })
      .pipe(finalize(() => this.carregando.set(false)))
      .subscribe({
        next: ({ analistas, gestores, unidades, totais }) => {
          this.analistas.set(analistas);
          this.gestores.set(gestores);
          this.unidadesAtivas.set(
            [...unidades].sort((a, b) => a.nome.localeCompare(b.nome, 'pt-BR')),
          );
          this.chamadosPorAnalista.set(totais);
        },
        error: () => this.erroCarregamento.set(true),
      });
  }

  protected alterarBusca(evento: Event): void {
    this.busca.set((evento.target as HTMLInputElement).value);
  }

  protected alterarSituacao(valor: string): void {
    this.filtroSituacao.set(valor as FiltroSituacao);
  }

  protected alterarFiltroPerfil(valor: string): void {
    this.filtroPerfil.set(valor as FiltroPerfil);
  }

  protected selecionarPerfil(perfil: PerfilMembro): void {
    if (this.analistaEmEdicao()) return;
    this.perfilSelecionado.set(perfil);
    const unidadeCtrl = this.form.controls.unidadeId;
    if (perfil === 'GESTOR_UNIDADE') {
      unidadeCtrl.setValidators([Validators.required]);
      if (!unidadeCtrl.value && this.unidadesAtivas().length) {
        unidadeCtrl.setValue(this.unidadesAtivas()[0].id);
      }
    } else {
      unidadeCtrl.clearValidators();
      unidadeCtrl.setValue('');
    }
    unidadeCtrl.updateValueAndValidity();
  }

  protected chamadosAtivos(membro: MembroEquipe): number | null {
    if (membro.perfil === 'GESTOR_UNIDADE') return null;
    const contagem = this.chamadosPorAnalista();
    return contagem ? (contagem.get(membro.id) ?? 0) : null;
  }

  // ---------- Cadastro / edição ----------

  protected abrirCadastro(): void {
    this.analistaEmEdicao.set(null);
    this.senhaGerada.set(null);
    this.errosForm.set([]);
    this.form.reset({ nome: '', email: '', unidadeId: '' });
    this.selecionarPerfil('ANALISTA_SUPORTE');
    this.modalFormAberto.set(true);
  }

  protected abrirEdicao(membro: MembroEquipe): void {
    this.analistaEmEdicao.set(membro);
    this.senhaGerada.set(null);
    this.perfilSelecionado.set(membro.perfil);
    this.errosForm.set([]);
    const unidadeCtrl = this.form.controls.unidadeId;
    if (membro.perfil === 'GESTOR_UNIDADE') {
      unidadeCtrl.setValidators([Validators.required]);
    } else {
      unidadeCtrl.clearValidators();
    }
    unidadeCtrl.updateValueAndValidity();
    this.form.reset({
      nome: membro.nome,
      email: membro.email,
      unidadeId: membro.unidade?.id ?? '',
    });
    this.modalFormAberto.set(true);
  }

  protected fecharForm(): void {
    if (this.salvando() || this.alterandoSituacao()) return;
    this.modalFormAberto.set(false);
    this.senhaGerada.set(null);
  }

  protected invalido(campo: CampoTexto): boolean {
    const control = this.form.controls[campo];
    return control.invalid && (control.touched || control.dirty);
  }

  protected classeCampo(campo: CampoTexto): string {
    return classeCampo(this.invalido(campo));
  }

  protected salvar(): void {
    this.errosForm.set([]);
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const valor = this.form.getRawValue();
    const emEdicao = this.analistaEmEdicao();
    const perfil = emEdicao ? emEdicao.perfil : this.perfilSelecionado();
    this.salvando.set(true);

    if (perfil === 'GESTOR_UNIDADE') {
      const payloadGestor = {
        nome: valor.nome.trim(),
        email: valor.email.trim().toLowerCase(),
        unidade_id: valor.unidadeId,
      };
      if (emEdicao) {
        this.gestorService
          .editar(emEdicao.id, payloadGestor)
          .pipe(finalize(() => this.salvando.set(false)))
          .subscribe({
            next: (gestor) => {
              this.substituirOuIncluirGestor(gestor);
              this.modalFormAberto.set(false);
              this.toast.sucesso(`Cadastro de ${gestor.nome} atualizado.`);
            },
            error: (erro) => this.errosForm.set(extrairMensagensErro(erro)),
          });
        return;
      }

      this.gestorService
        .cadastrar(payloadGestor)
        .pipe(finalize(() => this.salvando.set(false)))
        .subscribe({
          next: ({ gestor, senha_temporaria }) => {
            this.substituirOuIncluirGestor(gestor);
            this.senhaGerada.set({
              nome: gestor.nome,
              perfil: 'GESTOR_UNIDADE',
              senha: senha_temporaria,
            });
          },
          error: (erro) => this.errosForm.set(extrairMensagensErro(erro)),
        });
      return;
    }

    const payload: AnalistaRequest = {
      nome: valor.nome.trim(),
      email: valor.email.trim().toLowerCase(),
    };

    if (emEdicao) {
      this.analistaService
        .editar(emEdicao.id, payload)
        .pipe(finalize(() => this.salvando.set(false)))
        .subscribe({
          next: (analista) => {
            this.substituirOuIncluir(analista);
            this.modalFormAberto.set(false);
            this.toast.sucesso(`Cadastro de ${analista.nome} atualizado.`);
          },
          error: (erro) => this.errosForm.set(extrairMensagensErro(erro)),
        });
      return;
    }

    this.analistaService
      .cadastrar(payload)
      .pipe(finalize(() => this.salvando.set(false)))
      .subscribe({
        next: ({ analista, senha_temporaria }) => {
          this.substituirOuIncluir(analista);
          this.senhaGerada.set({
            nome: analista.nome,
            perfil: 'ANALISTA_SUPORTE',
            senha: senha_temporaria,
          });
        },
        error: (erro) => this.errosForm.set(extrairMensagensErro(erro)),
      });
  }

  protected copiarSenha(): void {
    const senha = this.senhaGerada()?.senha;
    if (!senha) return;
    navigator.clipboard
      .writeText(senha)
      .then(() => this.toast.sucesso('Senha temporária copiada.'))
      .catch(() => this.toast.erro('Não foi possível copiar. Selecione a senha e copie manualmente.'));
  }

  // ---------- Desativação / reativação ----------

  /** Sai do formulário de edição e pede confirmação, para não empilhar dois modais. */
  protected solicitarDesativacao(): void {
    const analista = this.analistaEmEdicao();
    if (!analista) return;
    this.modalFormAberto.set(false);
    this.analistaParaDesativar.set(analista);
  }

  protected cancelarDesativacao(): void {
    if (!this.alterandoSituacao()) this.analistaParaDesativar.set(null);
  }

  protected desativar(): void {
    const membro = this.analistaParaDesativar();
    if (!membro) return;

    this.alterandoSituacao.set(true);
    if (membro.perfil === 'GESTOR_UNIDADE') {
      this.gestorService
        .desativar(membro.id)
        .pipe(finalize(() => this.alterandoSituacao.set(false)))
        .subscribe({
          next: (atualizado) => {
            this.substituirOuIncluirGestor(atualizado);
            this.analistaParaDesativar.set(null);
            this.toast.sucesso(`Acesso de ${atualizado.nome} desativado.`);
          },
          error: (erro) => this.toast.erro(extrairMensagensErro(erro).join(' ')),
        });
      return;
    }

    this.analistaService
      .desativar(membro.id)
      .pipe(finalize(() => this.alterandoSituacao.set(false)))
      .subscribe({
        next: (atualizado) => {
          this.substituirOuIncluir(atualizado);
          this.analistaParaDesativar.set(null);
          this.toast.sucesso(`Acesso de ${atualizado.nome} desativado.`);
        },
        error: (erro) => this.toast.erro(extrairMensagensErro(erro).join(' ')),
      });
  }

  protected reativar(): void {
    const membro = this.analistaEmEdicao();
    if (!membro) return;

    this.errosForm.set([]);
    this.alterandoSituacao.set(true);
    if (membro.perfil === 'GESTOR_UNIDADE') {
      this.gestorService
        .reativar(membro.id)
        .pipe(finalize(() => this.alterandoSituacao.set(false)))
        .subscribe({
          next: (atualizado) => {
            this.substituirOuIncluirGestor(atualizado);
            this.modalFormAberto.set(false);
            this.toast.sucesso(`Acesso de ${atualizado.nome} reativado.`);
          },
          error: (erro) => this.errosForm.set(extrairMensagensErro(erro)),
        });
      return;
    }

    this.analistaService
      .reativar(membro.id)
      .pipe(finalize(() => this.alterandoSituacao.set(false)))
      .subscribe({
        next: (atualizado) => {
          this.substituirOuIncluir(atualizado);
          this.modalFormAberto.set(false);
          this.toast.sucesso(`Acesso de ${atualizado.nome} reativado.`);
        },
        error: (erro) => this.errosForm.set(extrairMensagensErro(erro)),
      });
  }

  // ---------- Helpers ----------

  private substituirOuIncluir(analista: Analista): void {
    this.analistas.update((lista) => {
      const existe = lista.some((a) => a.id === analista.id);
      return existe ? lista.map((a) => (a.id === analista.id ? analista : a)) : [...lista, analista];
    });
  }

  private substituirOuIncluirGestor(gestor: GestorUnidade): void {
    this.gestores.update((lista) => {
      const existe = lista.some((g) => g.id === gestor.id);
      return existe ? lista.map((g) => (g.id === gestor.id ? gestor : g)) : [...lista, gestor];
    });
  }
}

function normalizar(texto?: string | null): string {
  return (texto ?? '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .trim();
}
