import { ComponentFixture, TestBed } from '@angular/core/testing';

import { RecipeList } from './recipe-list';
import { RecipeSummary } from '../model/recipe.model';

/**
 * AC6: Mitglieder können gespeicherte Rezepte durchsuchen. Die Suche trifft
 * den Titel und die Quell-URL; die Abteilung grenzt zusätzlich ein.
 *
 * Issue #45: Ein Rezept ohne Webquelle (aus dem Gerichtstitel erzeugt) trägt
 * keine Adresse — die Liste nennt das statt einer Adresse, und die Suche
 * behandelt das fehlende Feld, ohne zu werfen.
 */
describe('RecipeList', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [RecipeList],
    });
  });

  const recipe = (
    id: number,
    title: string,
    sourceUrl: string | null,
    categories: RecipeSummary['categories'] = ['PRODUCE'],
  ): RecipeSummary => ({
    id,
    title,
    sourceUrl,
    baseServings: 4,
    activeMinutes: 20,
    totalMinutes: 45,
    categories,
    totalPrice: 12.5,
  });

  function render(
    recipes: readonly RecipeSummary[],
    empty = false,
  ): ComponentFixture<RecipeList> {
    const fixture = TestBed.createComponent(RecipeList);
    fixture.componentRef.setInput('recipes', recipes);
    fixture.componentRef.setInput('empty', empty);
    fixture.detectChanges();
    return fixture;
  }

  function titles(fixture: ComponentFixture<RecipeList>): string[] {
    const compiled = fixture.nativeElement as HTMLElement;
    return [...compiled.querySelectorAll('.mp-list__title')].map(
      (row) => row.textContent?.trim() ?? '',
    );
  }

  function search(fixture: ComponentFixture<RecipeList>, term: string): void {
    const compiled = fixture.nativeElement as HTMLElement;
    const field = compiled.querySelector('#recipe-search') as HTMLInputElement;
    field.value = term;
    field.dispatchEvent(new Event('input'));
    fixture.detectChanges();
  }

  it('shows every recipe without a search term', () => {
    const fixture = render([recipe(1, 'Linsencurry', 'https://a.example/1')]);

    expect(titles(fixture)).toEqual(['Linsencurry']);
  });

  it('filters the list by the search term', () => {
    const fixture = render([
      recipe(1, 'Linsencurry', 'https://a.example/1'),
      recipe(2, 'Kartoffelsuppe', 'https://b.example/2'),
    ]);

    search(fixture, 'suppe');

    expect(titles(fixture)).toEqual(['Kartoffelsuppe']);
  });

  it('searches the source URL as well as the title', () => {
    const fixture = render([
      recipe(1, 'Linsencurry', 'https://a.example/1'),
      recipe(2, 'Kartoffelsuppe', 'https://b.example/2'),
    ]);

    search(fixture, 'b.example');

    expect(titles(fixture)).toEqual(['Kartoffelsuppe']);
  });

  it('shows the empty state when no recipe matches', () => {
    const fixture = render([recipe(1, 'Linsencurry', 'https://a.example/1')]);

    search(fixture, 'gibtsnicht');

    expect(titles(fixture)).toEqual([]);
    expect((fixture.nativeElement as HTMLElement).textContent).toContain(
      'Keine Rezepte passen zur Suche',
    );
  });

  it('shows the hint that the household has no recipes at all', () => {
    const fixture = render([], true);

    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Noch keine Rezepte');
  });

  it('names the missing web source instead of an address', () => {
    const fixture = render([recipe(1, 'Linsencurry', null)]);

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Ohne Webquelle');
    expect(text).not.toContain('null');
  });

  it('does not match a recipe without a web source when searching for an address', () => {
    const fixture = render([
      recipe(1, 'Linsencurry', null),
      recipe(2, 'Kartoffelsuppe', 'https://b.example/2'),
    ]);

    search(fixture, 'b.example');

    expect(titles(fixture)).toEqual(['Kartoffelsuppe']);
  });

  it('finds a recipe without a web source by its title', () => {
    const fixture = render([
      recipe(1, 'Linsencurry', null),
      recipe(2, 'Kartoffelsuppe', 'https://b.example/2'),
    ]);

    search(fixture, 'linsen');

    expect(titles(fixture)).toEqual(['Linsencurry']);
  });
});
