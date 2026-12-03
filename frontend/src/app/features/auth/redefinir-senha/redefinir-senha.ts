import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { finalize, startWith } from 'rxjs';
import { AuthService } from '../../../core/services/auth.service';
import { extrairMensagensErro } from '../../../shared/utils/api-error';
import {
  REGRAS_SENHA,
  senhaForteValidator,
  senhasIguaisValidator,
} from '../../../shared/utils/senha-forte';

@Component({
  selector: 'app-redefinir-senha',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './redefinir-senha.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RedefinirSenha implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly authService = inject(AuthService);

  protected readonly regrasSenha = REGRAS_SENHA;
  protected readonly token = signal<string>('');
  protected readonly carregando = signal(false);
  protected readonly concluido = signal(false);
  protected readonly mostrarSenha = signal(false);
  protected readonly mostrarConfirmacao = signal(false);
  protected readonly erros = signal<string[]>([]);
  protected readonly tokenInvalido = signal(false);

  protected readonly form = this.fb.nonNullable.group(
    {
      senha: ['', [Validators.required, senhaForteValidator]],
      confirmacaoSenha: ['', [Validators.required]],
    },
    { validators: senhasIguaisValidator },
  );

  private readonly senhaAtual = toSignal(
    this.form.controls.senha.valueChanges.pipe(startWith(this.form.controls.senha.value)),
    { initialValue: '' },
  );

  protected readonly checklistSenha = computed(() => {
    const valor = this.senhaAtual();
    return this.regrasSenha.map((regra) => ({
      ...regra,
      atendida: regra.atende(valor),
    }));
  });

  ngOnInit(): void {
    const tokenUrl = this.route.snapshot.queryParamMap.get('token')?.trim() ?? '';
    this.token.set(tokenUrl);
    if (tokenUrl) {
      // Remove o token sensível da barra de endereços assim que lido (mesmo padrão de ConfirmarEmail).
      void this.router
        .navigate([], { relativeTo: this.route, queryParams: {}, replaceUrl: true })
        .catch(() => false);
    } else {
      this.tokenInvalido.set(true);
    }
  }

  protected redefinir(): void {
    this.erros.set([]);
    if (this.form.invalid || !this.token()) {
      this.form.markAllAsTouched();
      return;
    }

    const { senha } = this.form.getRawValue();
    this.carregando.set(true);

    this.authService
      .redefinirSenha(this.token(), senha)
      .pipe(finalize(() => this.carregando.set(false)))
      .subscribe({
        next: () => {
          this.concluido.set(true);
        },
        error: (erro) => {
          if (erro instanceof HttpErrorResponse && erro.status === 422) {
            const motivo = erro.error?.errors?.[0];
            if (
              motivo === 'TOKEN_INVALIDO' ||
              motivo === 'TOKEN_EXPIRADO' ||
              motivo === 'TOKEN_UTILIZADO' ||
              motivo === 'TOKEN_SUBSTITUIDO'
            ) {
              this.tokenInvalido.set(true);
              this.erros.set([erro.error?.message ?? 'Link de recuperação inválido ou expirado.']);
              return;
            }
          }
          const mensagens = extrairMensagensErro(erro);
          this.erros.set(
            mensagens.length ? mensagens : ['Não foi possível redefinir sua senha. Tente novamente.'],
          );
        },
      });
  }

  protected invalido(campo: 'senha' | 'confirmacaoSenha'): boolean {
    const controle = this.form.controls[campo];
    return controle.invalid && (controle.touched || controle.dirty);
  }

  protected senhasDiferentes(): boolean {
    const confirmacao = this.form.controls.confirmacaoSenha;
    return this.form.hasError('senhasDiferentes') && (confirmacao.touched || confirmacao.dirty);
  }
}
