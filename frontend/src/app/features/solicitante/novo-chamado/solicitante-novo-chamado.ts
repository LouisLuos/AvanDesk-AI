import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { finalize, forkJoin } from 'rxjs';
import { ChamadoService } from '../../../core/services/chamado.service';
import { SolicitanteChamadoService } from '../../../core/services/solicitante-chamado.service';
import { ToastService } from '../../../core/services/toast.service';
import { ItemLista } from '../../../shared/models/chamado.model';
import { extrairMensagensErro } from '../../../shared/utils/api-error';

const TAMANHO_MAXIMO_ANEXO = 5 * 1024 * 1024;
const MAXIMO_ANEXOS = 5;
const TIPOS_ANEXO = [
  'image/png',
  'image/jpeg',
  'image/jpg',
  'image/webp',
  'application/pdf',
  'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  'application/vnd.ms-excel',
];
const EXTENSOES_ANEXO = ['jpg', 'jpeg', 'png', 'webp', 'pdf', 'xlsx', 'xls'];

interface AnexoRascunho {
  id: string;
  arquivo: File;
  nome: string;
  tamanhoFormatado: string;
}

@Component({
  selector: 'app-solicitante-novo-chamado',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './solicitante-novo-chamado.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SolicitanteNovoChamado implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly router = inject(Router);
  private readonly solicitanteService = inject(SolicitanteChamadoService);
  private readonly chamadoService = inject(ChamadoService);
  private readonly toast = inject(ToastService);

  protected readonly carregandoOpcoes = signal(true);
  protected readonly erroOpcoes = signal(false);
  protected readonly enviando = signal(false);
  protected readonly errosApi = signal<string[]>([]);

  protected readonly unidades = signal<Array<{ id: string; nome: string }>>([]);
  protected readonly categorias = signal<ItemLista[]>([]);
  protected readonly sistemas = signal<ItemLista[]>([]);

  protected readonly anexos = signal<AnexoRascunho[]>([]);
  protected readonly erroAnexo = signal<string | null>(null);
  protected readonly arrastando = signal(false);

  protected readonly form = this.fb.nonNullable.group({
    unidadeId: ['', Validators.required],
    categoriaId: ['', Validators.required],
    sistemaId: [''],
    descricao: ['', [Validators.required, Validators.minLength(10), Validators.maxLength(2000)]],
  });

  protected readonly tamanhoDescricao = computed(() => this.form.controls.descricao.value.length);

  ngOnInit(): void {
    this.carregarOpcoes();
  }

  protected carregarOpcoes(): void {
    this.carregandoOpcoes.set(true);
    this.erroOpcoes.set(false);
    this.solicitanteService
      .obterOpcoes()
      .pipe(finalize(() => this.carregandoOpcoes.set(false)))
      .subscribe({
        next: (opcoes) => {
          this.unidades.set(opcoes.unidades ?? []);
          this.categorias.set(opcoes.categorias ?? []);
          this.sistemas.set(opcoes.sistemas_equipamentos ?? []);
          const padrao = opcoes.unidade_padrao_id || opcoes.unidades?.[0]?.id || '';
          if (padrao) {
            this.form.controls.unidadeId.setValue(padrao);
          }
        },
        error: () => this.erroOpcoes.set(true),
      });
  }

  protected aoSelecionarArquivos(evento: Event): void {
    const input = evento.target as HTMLInputElement;
    this.adicionarArquivos(input.files);
    input.value = '';
  }

  protected aoArrastar(evento: DragEvent, ativo: boolean): void {
    evento.preventDefault();
    this.arrastando.set(ativo);
  }

  protected aoSoltar(evento: DragEvent): void {
    evento.preventDefault();
    this.arrastando.set(false);
    this.adicionarArquivos(evento.dataTransfer?.files ?? null);
  }

  protected removerAnexo(id: string): void {
    this.anexos.update((lista) => lista.filter((a) => a.id !== id));
  }

  protected enviar(): void {
    this.errosApi.set([]);
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const v = this.form.getRawValue();
    this.enviando.set(true);
    const anexosParaEnviar = this.anexos();

    this.solicitanteService
      .abrirChamado({
        unidade_id: v.unidadeId,
        categoria_id: v.categoriaId,
        ...(v.sistemaId ? { sistema_equipamento_id: v.sistemaId } : {}),
        descricao: v.descricao.trim(),
      })
      .subscribe({
        next: (chamado) => {
          if (!anexosParaEnviar.length) {
            this.enviando.set(false);
            this.toast.sucesso(`Chamado ${chamado.codigo} aberto com sucesso.`);
            this.router.navigate(['/solicitante/chamados', chamado.id]);
            return;
          }

          forkJoin(
            anexosParaEnviar.map((item) => this.chamadoService.uploadAnexo(chamado.id, item.arquivo)),
          )
            .pipe(finalize(() => this.enviando.set(false)))
            .subscribe({
              next: () => {
                this.toast.sucesso(
                  `Chamado ${chamado.codigo} aberto com ${anexosParaEnviar.length} anexo(s).`,
                );
                this.router.navigate(['/solicitante/chamados', chamado.id]);
              },
              error: (errUpload) => {
                const msg = extrairMensagensErro(errUpload)[0] ?? 'Falha ao enviar um ou mais anexos.';
                this.toast.erro(`Chamado ${chamado.codigo} aberto, mas houve erro nos anexos: ${msg}`);
                this.router.navigate(['/solicitante/chamados', chamado.id]);
              },
            });
        },
        error: (err) => {
          this.enviando.set(false);
          this.errosApi.set(extrairMensagensErro(err));
        },
      });
  }

  private adicionarArquivos(arquivos: FileList | null): void {
    if (!arquivos?.length) return;
    this.erroAnexo.set(null);
    const validos: AnexoRascunho[] = [];
    const disponiveis = MAXIMO_ANEXOS - this.anexos().length;
    if (disponiveis <= 0) {
      this.erroAnexo.set(`Limite máximo de ${MAXIMO_ANEXOS} anexos por chamado atingido.`);
      return;
    }

    for (const arquivo of Array.from(arquivos)) {
      if (validos.length >= disponiveis) {
        this.erroAnexo.set(`Limite máximo de ${MAXIMO_ANEXOS} anexos por chamado atingido.`);
        break;
      }
      if (arquivo.name.includes('..') || arquivo.name.includes('/') || arquivo.name.includes('\\')) {
        this.erroAnexo.set(`"${arquivo.name}" possui caracteres inválidos no nome.`);
        continue;
      }
      const extensao = arquivo.name.split('.').pop()?.toLowerCase() ?? '';
      const extensaoValida = EXTENSOES_ANEXO.includes(extensao);
      const mimeValido = !arquivo.type || TIPOS_ANEXO.includes(arquivo.type);
      if (!extensaoValida || !mimeValido) {
        this.erroAnexo.set(
          `"${arquivo.name}" não é um formato permitido (JPG, PNG, WebP, PDF, XLSX ou XLS).`,
        );
        continue;
      }
      if (arquivo.size > TAMANHO_MAXIMO_ANEXO) {
        this.erroAnexo.set(`"${arquivo.name}" ultrapassa o limite de 5 MB.`);
        continue;
      }
      validos.push({
        id: crypto.randomUUID(),
        arquivo,
        nome: arquivo.name,
        tamanhoFormatado:
          arquivo.size < 1024 * 1024
            ? `${Math.max(1, Math.round(arquivo.size / 1024))} KB`
            : `${(arquivo.size / (1024 * 1024)).toFixed(1).replace('.', ',')} MB`,
      });
    }
    this.anexos.update((lista) => [...lista, ...validos]);
  }
}
