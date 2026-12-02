import { ComponentFixture, TestBed } from '@angular/core/testing';

import { RecipeImportConfirm } from './recipe-import-confirm';
import { RecipeImportProposal } from '../model/recipe.model';

/**
 * AC2: Der Vorschlag nennt Zutaten, Mengen, Zeiten, Abteilungen und Preise zur
 * Bestätigung — und je Angabe darf korrigiert werden.
 *
 * Die Korrektur muss bis zum Speichern durchkommen: der Output `confirmed`
 * trägt die berichtigten Zutaten (AC3).
 */
describe('RecipeImportConfirm', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [RecipeImportConfirm],
    });
  });

  const proposal = (): RecipeImportProposal => ({
    sourceUrl: 'https://chef.example/pasta',
    title: 'Carbonara',
    baseServings: 4,
    activeMinutes: 20,
    totalMinutes: 45,
    sourceHint: 'Mit Guanciale',
    ingredients: [
      {
        name: 'Spaghetti',
        amount: 500,
        unit: 'g',
        note: null,
        price: 2.5,
        category: 'GROCERIES',
      },
      {
        name: 'Pancetta',
        amount: 200,
        unit: 'g',
        note: 'in Scheiben',
        price: 4,
        category: 'MEAT',
      },
    ],
    hints: ['Scharf anbraten'],
  });

  async function render(): Promise<ComponentFixture<RecipeImportConfirm>> {
    const fixture = TestBed.createComponent(RecipeImportConfirm);
    fixture.componentRef.setInput('proposal', proposal());
    fixture.detectChanges();
    // Der Vorschlag füllt das Formular im Effekt — die Werte stehen danach.
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture;
  }

  /** Die Eingabefelder der Zutatentabelle in der Reihenfolge der Spalten. */
  function fields(
    fixture: ComponentFixture<RecipeImportConfirm>,
  ): { inputs: HTMLInputElement[]; selects: HTMLSelectElement[] } {
    const compiled = fixture.nativeElement as HTMLElement;
    return {
      inputs: [...compiled.querySelectorAll('tbody input')] as HTMLInputElement[],
      selects: [...compiled.querySelectorAll('tbody select')] as HTMLSelectElement[],
    };
  }

  it('shows the proposed ingredients with their values', async () => {
    const fixture = await render();

    const { inputs, selects } = fields(fixture);
    expect(inputs.length).toBe(6);
    expect(inputs[0].value).toBe('500');
    expect(inputs[1].value).toBe('g');
    expect(selects[0].value).toBe('GROCERIES');
    expect(inputs[2].value).toBe('2.5');
  });

  it('offers the seven categories for every ingredient', async () => {
    const fixture = await render();

    const { selects } = fields(fixture);
    const options = [...selects[0].querySelectorAll('option')].map((option) => option.value);
    expect(options).toEqual([
      '',
      'PRODUCE',
      'MEAT',
      'SEAFOOD',
      'DAIRY_EGGS',
      'GROCERIES',
      'DRINKS',
      'SPICES_PANTRY',
    ]);
  });

  it('reports the corrected amount and price to the page', async () => {
    const fixture = await render();
    const confirmed: unknown[] = [];
    fixture.componentInstance.confirmed.subscribe((value) => confirmed.push(value));

    const { inputs } = fields(fixture);
    inputs[0].value = '750';
    inputs[0].dispatchEvent(new Event('input'));
    inputs[2].value = '3.25';
    inputs[2].dispatchEvent(new Event('input'));
    fixture.detectChanges();

    (fixture.nativeElement.querySelector('button') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(confirmed).toHaveLength(1);
    const value = confirmed[0] as {
      ingredients: { name: string; amount: number | null; price: number | null }[];
    };
    expect(value.ingredients[0].name).toBe('Spaghetti');
    expect(value.ingredients[0].amount).toBe(750);
    expect(value.ingredients[0].price).toBe(3.25);
  });

  it('reports a corrected category', async () => {
    const fixture = await render();
    const confirmed: { ingredients: readonly { category: string | null }[] }[] = [];
    fixture.componentInstance.confirmed.subscribe((value) => confirmed.push(value));

    const { selects } = fields(fixture);
    selects[0].value = 'PRODUCE';
    selects[0].dispatchEvent(new Event('input'));
    fixture.detectChanges();

    (fixture.nativeElement.querySelector('button') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(confirmed[0].ingredients[0].category).toBe('PRODUCE');
  });

  it('keeps the proposed value when a number field is left empty', async () => {
    const fixture = await render();
    const confirmed: {
      ingredients: readonly { amount: number | null; price: number | null }[];
    }[] = [];
    fixture.componentInstance.confirmed.subscribe((value) => confirmed.push(value));

    const { inputs } = fields(fixture);
    inputs[0].value = '';
    inputs[0].dispatchEvent(new Event('input'));
    fixture.detectChanges();

    (fixture.nativeElement.querySelector('button') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(confirmed[0].ingredients[0].amount).toBe(500);
  });

  it('blocks the release when a number field holds a non-numeric value', async () => {
    const fixture = await render();
    const confirmed: unknown[] = [];
    fixture.componentInstance.confirmed.subscribe((value) => confirmed.push(value));

    const { inputs } = fields(fixture);
    inputs[0].value = 'viel';
    inputs[0].dispatchEvent(new Event('input'));
    fixture.detectChanges();

    (fixture.nativeElement.querySelector('button') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(confirmed).toHaveLength(0);
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Die Menge muss eine Zahl sein.');
  });
});
