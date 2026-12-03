import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { RedefinirSenha } from './redefinir-senha';

describe('RedefinirSenha', () => {
  let fixture: ComponentFixture<RedefinirSenha>;
  let http: HttpTestingController;
  let elemento: HTMLElement;

  function configurar(token?: string): void {
    TestBed.configureTestingModule({
      imports: [RedefinirSenha],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { queryParamMap: convertToParamMap(token ? { token } : {}) } },
        },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(RedefinirSenha);
    elemento = fixture.nativeElement as HTMLElement;
    fixture.detectChanges();
  }

  afterEach(() => http.verify());

  it('deve exibir erro imediato quando não houver token na URL', () => {
    configurar();
    expect(elemento.querySelector('#erro-token-invalido')).not.toBeNull();
    expect(elemento.querySelector('#btn-redefinir-senha')).toBeNull();
  });

  it('deve redefinir a senha quando token e senha forte forem válidos', () => {
    configurar('token-seguro-123');

    const inputSenha = elemento.querySelector('#nova-senha') as HTMLInputElement;
    const inputConf = elemento.querySelector('#confirmacao-senha') as HTMLInputElement;
    inputSenha.value = 'NovaSenha@2026';
    inputSenha.dispatchEvent(new Event('input'));
    inputConf.value = 'NovaSenha@2026';
    inputConf.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    (elemento.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    fixture.detectChanges();

    const req = http.expectOne('/api/v1/auth/redefinir-senha');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ token: 'token-seguro-123', nova_senha: 'NovaSenha@2026' });
    req.flush({ status_code: 200, message: 'Senha redefinida com sucesso.', data: null, errors: null });
    fixture.detectChanges();

    expect(elemento.querySelector('#aviso-senha-redefinida')).not.toBeNull();
  });

  it('deve exibir estado de link inválido quando a API responder 422 TOKEN_EXPIRADO', () => {
    configurar('token-expirado');

    const inputSenha = elemento.querySelector('#nova-senha') as HTMLInputElement;
    const inputConf = elemento.querySelector('#confirmacao-senha') as HTMLInputElement;
    inputSenha.value = 'NovaSenha@2026';
    inputSenha.dispatchEvent(new Event('input'));
    inputConf.value = 'NovaSenha@2026';
    inputConf.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    (elemento.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    fixture.detectChanges();

    http.expectOne('/api/v1/auth/redefinir-senha').flush(
      { status_code: 422, message: 'Este link expirou.', data: null, errors: ['TOKEN_EXPIRADO'] },
      { status: 422, statusText: 'Unprocessable Content' },
    );
    fixture.detectChanges();

    expect(elemento.querySelector('#erro-token-invalido')?.textContent).toContain('Este link expirou.');
  });
});
