import { ComponentFixture, TestBed } from '@angular/core/testing';

import { Pantry } from './pantry';
import { PantryStock } from '../model/pantry.model';

/**
 * AC47, AC48: der Vorratsbestand lässt sich von Hand korrigieren — die
 * Sollmenge ersetzt den Bestand, und der Aufrufer führt die Korrektur aus.
 */
describe('Pantry', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [Pantry],
    });
  });

  const stocks = (): readonly PantryStock[] => [
    { id: 1, name: 'Kartoffeln', amount: 2.5, unit: 'kg', updatedAt: '2026-03-02T10:00:00Z' },
  ];

  async function render(): Promise<ComponentFixture<Pantry>> {
    const fixture = TestBed.createComponent(Pantry);
    fixture.componentRef.setInput('stocks', stocks());
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture;
  }

  /** Das Korrekturfeld und der Korrekturknopf des Artikels. */
  function correctionControls(fixture: ComponentFixture<Pantry>) {
    const compiled = fixture.nativeElement as HTMLElement;
    const input = compiled.querySelector('#correct-1') as HTMLInputElement;
    const button = [...compiled.querySelectorAll('button')].find((candidate) =>
      (candidate.textContent ?? '').includes('Bestand korrigieren'),
    ) as HTMLButtonElement;
    return { input, button };
  }

  it('offers a correction field and a correction action for every article', async () => {
    const fixture = await render();

    const { input, button } = correctionControls(fixture);
    expect(input).toBeTruthy();
    expect(button).toBeTruthy();
  });

  it('reports the corrected amount to the page', async () => {
    const fixture = await render();
    const corrections: { stock: PantryStock; amount: number }[] = [];
    fixture.componentInstance.correctRequested.subscribe((value) => corrections.push(value));

    const { input, button } = correctionControls(fixture);
    input.value = '3.5';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    button.click();
    fixture.detectChanges();

    expect(corrections).toHaveLength(1);
    expect(corrections[0].stock.id).toBe(1);
    expect(corrections[0].amount).toBe(3.5);
  });

  it('blocks a negative amount and names the reason', async () => {
    const fixture = await render();
    const corrections: unknown[] = [];
    fixture.componentInstance.correctRequested.subscribe((value) => corrections.push(value));

    const { input, button } = correctionControls(fixture);
    input.value = '-1';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).textContent).toContain(
      'Die Sollmenge darf nicht negativ sein.',
    );
    expect(button.disabled).toBe(true);
  });

  it('blocks a non-numeric amount and names the reason', async () => {
    const fixture = await render();
    const corrections: unknown[] = [];
    fixture.componentInstance.correctRequested.subscribe((value) => corrections.push(value));

    const { input, button } = correctionControls(fixture);
    input.value = 'viel';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Die Sollmenge ist keine Zahl.');
    expect(button.disabled).toBe(true);
  });
});
