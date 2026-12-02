import { ComponentFixture, TestBed } from '@angular/core/testing';

import { ShoppingList } from './shopping-list';
import { ShoppingListItem } from '../model/shopping-list.model';

/**
 * AC43: Das Abhaken gilt für alle Mitglieder — der Zustand „besorgt" steht am
 * Artikel selbst, nicht an einer Person.
 *
 * AC54: Ein abgehakter Artikel bleibt bis zum Wechsel des aktiven Plans
 * sichtbar — er verschwindet nicht einfach aus der Liste.
 */
describe('ShoppingList', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [ShoppingList],
    });
  });

  const item = (overrides: Partial<ShoppingListItem> = {}): ShoppingListItem => ({
    id: null,
    name: 'Linsen',
    amount: 500,
    unit: 'g',
    price: 2.5,
    category: 'PRODUCE',
    checked: false,
    own: false,
    planEntryId: 1,
    ingredientId: 7,
    ...overrides,
  });

  function render(items: readonly ShoppingListItem[]): ComponentFixture<ShoppingList> {
    const fixture = TestBed.createComponent(ShoppingList);
    fixture.componentRef.setInput('items', items);
    fixture.detectChanges();
    return fixture;
  }

  function rows(fixture: ComponentFixture<ShoppingList>): string[] {
    const compiled = fixture.nativeElement as HTMLElement;
    return [...compiled.querySelectorAll('tbody tr')].map((row) =>
      // Die Währung trägt ein geschütztes Leerzeichen — für den Vergleich
      // wird es zum gewöhnlichen.
      (row.textContent ?? '').replace(/\u00a0/g, ' ').trim(),
    );
  }

  it('shows the article with its amount and price', () => {
    const fixture = render([item()]);

    expect(rows(fixture)[0]).toContain('Linsen');
    expect(rows(fixture)[0]).toContain('500 g');
    expect(rows(fixture)[0]).toContain('2,50 €');
  });

  it('marks a checked article as „besorgt" and keeps it visible', () => {
    const fixture = render([item({ checked: true })]);

    expect(rows(fixture)).toHaveLength(1);
    expect(rows(fixture)[0]).toContain('besorgt');
  });

  it('keeps the checked article next to the open ones', () => {
    const fixture = render([
      item({ name: 'Linsen', checked: true }),
      item({ name: 'Kartoffeln', id: 5, own: true, planEntryId: null, ingredientId: null }),
    ]);

    expect(rows(fixture)).toHaveLength(2);
    expect(rows(fixture)[0]).toContain('besorgt');
    expect(rows(fixture)[1]).not.toContain('besorgt');
  });

  it('offers the check action for every open article', () => {
    const fixture = render([item({ name: 'Linsen' })]);

    const compiled = fixture.nativeElement as HTMLElement;
    const buttons = [...compiled.querySelectorAll('button')];
    expect(buttons.map((button) => button.textContent?.trim())).toContain('Abhaken');
  });

  it('reports the check of an article to the page', () => {
    const fixture = render([item({ name: 'Linsen' })]);
    const checked: ShoppingListItem[] = [];
    fixture.componentInstance.checkRequested.subscribe((entry) => checked.push(entry));

    const compiled = fixture.nativeElement as HTMLElement;
    const button = [...compiled.querySelectorAll('button')].find(
      (entry) => entry.textContent?.trim() === 'Abhaken',
    ) as HTMLButtonElement;
    button.click();
    fixture.detectChanges();

    expect(checked.map((entry) => entry.name)).toEqual(['Linsen']);
  });

  it('offers the removal only for own articles', () => {
    const fixture = render([
      item({ name: 'Linsen' }),
      item({ name: 'Eigener Artikel', id: 3, own: true, planEntryId: null, ingredientId: null }),
    ]);

    const compiled = fixture.nativeElement as HTMLElement;
    const labels = [...compiled.querySelectorAll('button')].map(
      (button) => button.textContent?.trim(),
    );

    expect(labels.filter((label) => label === 'Entfernen')).toHaveLength(1);
  });

  it('shows the empty state when there is nothing to buy', () => {
    const fixture = render([]);

    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Nichts zu kaufen');
  });
});
