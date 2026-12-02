import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ChatThreadComponent } from './chat-thread';
import { MensagemChatItem } from '../../models/chamado.model';

describe('ChatThreadComponent (HU18)', () => {
  let fixture: ComponentFixture<ChatThreadComponent>;
  let component: ChatThreadComponent;

  const mensagensMock: MensagemChatItem[] = [
    {
      id: 'm1',
      canal: 'PORTAL',
      direcao: 'RECEBIDO',
      conteudo: 'Impressora com luz vermelha.',
      dataHoraLocal: '02/12/2026 10:00',
      autorNome: 'Ana Ribeiro',
      interna: false,
    },
    {
      id: 'm2',
      canal: 'PORTAL',
      direcao: 'ENVIADO',
      conteudo: 'Verificando fila de spooler no servidor.',
      dataHoraLocal: '02/12/2026 10:05',
      autorNome: 'Analista 01',
      interna: true,
    },
  ];

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ChatThreadComponent],
    }).compileComponents();

    fixture = TestBed.createComponent(ChatThreadComponent);
    component = fixture.componentInstance;
  });

  it('deve exibir badge de Nota Interna e permitir envio como nota interna para ANALISTA', () => {
    fixture.componentRef.setInput('mensagens', mensagensMock);
    fixture.componentRef.setInput('perfil', 'ANALISTA');
    fixture.componentRef.setInput('permitirNotaInterna', true);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Nota interna (só TI)');

    const enviadoSpy = vi.fn();
    component.enviarMensagem.subscribe(enviadoSpy);

    const checkbox = el.querySelector('#chk-chat-nota-interna') as HTMLInputElement;
    checkbox.click();
    fixture.detectChanges();

    const textarea = el.querySelector('#chat-thread-input') as HTMLTextAreaElement;
    textarea.value = 'Anotação interna da TI';
    textarea.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    const botao = el.querySelector('#btn-enviar-mensagem-chat') as HTMLButtonElement;
    botao.click();

    expect(enviadoSpy).toHaveBeenCalledWith({
      conteudo: 'Anotação interna da TI',
      interna: true,
    });
  });

  it('deve disparar atualizarThread no polling de 15s e em visibilitychange quando aba visível', () => {
    vi.useFakeTimers();
    fixture.componentRef.setInput('mensagens', []);
    fixture.componentRef.setInput('perfil', 'SOLICITANTE');
    fixture.componentRef.setInput('intervaloPollingMs', 15000);

    const atualizarSpy = vi.fn();
    component.atualizarThread.subscribe(atualizarSpy);

    fixture.detectChanges();

    vi.advanceTimersByTime(15000);
    expect(atualizarSpy).toHaveBeenCalledTimes(1);

    document.dispatchEvent(new Event('visibilitychange'));
    expect(atualizarSpy).toHaveBeenCalledTimes(2);

    vi.useRealTimers();
  });
});
