import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthService } from '../../../core/services/auth.service';
import { extrairMensagensErro } from '../../../shared/utils/api-error';

@Component({
  selector: 'app-esqueci-senha',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './esqueci-senha.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EsqueciSenha {
  private readonly fb = inject(FormBuilder);
  private readonly authService = inject(AuthService);

  protected readonly carregando = signal(false);
  protected readonly mensagemSucesso = signal<string | null>(null);
  protected readonly erros = signal<string[]>([]);

  protected readonly form = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email, Validators.maxLength(254)]],
  });

  protected enviar(): void {
    this.erros.set([]);
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const { email } = this.form.getRawValue();
    this.carregando.set(true);

    this.authService
      .solicitarRecuperacaoSenha(email)
      .pipe(finalize(() => this.carregando.set(false)))
      .subscribe({
        next: (mensagem) => {
          this.mensagemSucesso.set(mensagem);
        },
        error: (erro) => {
          const mensagens = extrairMensagensErro(erro);
          this.erros.set(
            mensagens.length ? mensagens : ['Não foi possível processar a solicitação. Tente novamente.'],
          );
        },
      });
  }

  protected invalido(): boolean {
    const controle = this.form.controls.email;
    return controle.invalid && (controle.touched || controle.dirty);
  }
}
