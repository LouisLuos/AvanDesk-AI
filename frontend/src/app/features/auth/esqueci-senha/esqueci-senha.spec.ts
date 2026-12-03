import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { EsqueciSenha } from './esqueci-senha';

describe('EsqueciSenha', () => {
  let fixture: ComponentFixture<EsqueciSenha>;
  let http: HttpTestingController;
  let elemento: HTMLElement;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [EsqueciSenha],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();

    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(EsqueciSenha);
    elemento = fixture.nativeElement as HTMLElement;
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('deve enviar solicitação para /api/v1/auth/esqueci-senha e exibir confirmação neutra', () => {
    const input = elemento.querySelector('#email-recuperacao') as HTMLInputElement;
    input.value = 'ana.souza@lumen.local';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    (elemento.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    fixture.detectChanges();

    const req = http.expectOne('/api/v1/auth/esqueci-senha');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ email: 'ana.souza@lumen.local' });
    req.flush({
      status_code: 202,
      message: 'Se houver uma conta ativa com este e-mail, enviamos um link para redefinir sua senha.',
      data: null,
      errors: null,
    });
    fixture.detectChanges();

    expect(elemento.querySelector('#aviso-recuperacao-enviada')?.textContent).toContain(
      'Se houver uma conta ativa com este e-mail',
    );
  });
});
