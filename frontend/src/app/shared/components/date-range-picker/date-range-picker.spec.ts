import { ComponentFixture, TestBed } from '@angular/core/testing';
import { DateRangePicker } from './date-range-picker';

describe('DateRangePicker', () => {
  let fixture: ComponentFixture<DateRangePicker>;
  let componente: DateRangePicker;
  let elemento: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [DateRangePicker],
    });
    fixture = TestBed.createComponent(DateRangePicker);
    componente = fixture.componentInstance;
    fixture.componentRef.setInput('inicio', '2026-12-01');
    fixture.componentRef.setInput('fim', '2026-12-10');
    elemento = fixture.nativeElement as HTMLElement;
    fixture.detectChanges();
  });

  it('deve selecionar intervalo com 1º clique (início) e 2º clique (fim)', () => {
    let emitido: { inicio: string; fim: string } | undefined;
    componente.intervaloSelecionado.subscribe((val) => (emitido = val));

    (elemento.querySelector('#btn-calendario-intervalo') as HTMLButtonElement).click();
    fixture.detectChanges();

    (elemento.querySelector('button[data-iso="2026-12-05"]') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(emitido).toBeUndefined();

    (elemento.querySelector('button[data-iso="2026-12-12"]') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(emitido).toEqual({ inicio: '2026-12-05', fim: '2026-12-12' });
    expect(elemento.querySelector('[role="dialog"]')).toBeNull();
  });

  it('deve inverter automaticamente quando o 2º clique for anterior ao 1º', () => {
    let emitido: { inicio: string; fim: string } | undefined;
    componente.intervaloSelecionado.subscribe((val) => (emitido = val));

    (elemento.querySelector('#btn-calendario-intervalo') as HTMLButtonElement).click();
    fixture.detectChanges();

    (elemento.querySelector('button[data-iso="2026-12-15"]') as HTMLButtonElement).click();
    (elemento.querySelector('button[data-iso="2026-12-03"]') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(emitido).toEqual({ inicio: '2026-12-03', fim: '2026-12-15' });
  });
});
