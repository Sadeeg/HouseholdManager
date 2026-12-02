import { ComponentFixture, TestBed } from '@angular/core/testing';

import { RecipeDetail } from './recipe-detail';
import { Recipe } from '../model/recipe.model';

/**
 * Issue #45: Ein Rezept ohne Webquelle (aus dem Gerichtstitel erzeugt) trägt
 * keine Adresse — die Detailanzeige nennt das statt einer Adresse.
 */
describe('RecipeDetail', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [RecipeDetail],
    });
  });

  const recipe = (sourceUrl: string | null): Recipe => ({
    id: 1,
    sourceUrl,
    title: 'Linsencurry',
    baseServings: 4,
    activeMinutes: 20,
    totalMinutes: 45,
    sourceHint: null,
    ingredients: [],
    notes: [],
    createdAt: '2026-03-02T10:00:00Z',
  });

  function render(sourceUrl: string | null): ComponentFixture<RecipeDetail> {
    const fixture = TestBed.createComponent(RecipeDetail);
    fixture.componentRef.setInput('recipe', recipe(sourceUrl));
    fixture.detectChanges();
    return fixture;
  }

  it('names the missing web source instead of an address', () => {
    const fixture = render(null);

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Ohne Webquelle');
    expect(text).not.toContain('null');
  });

  it('shows the source of a recipe with a web source', () => {
    const fixture = render('https://a.example/1');

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('https://a.example/1');
    expect(text).not.toContain('Ohne Webquelle');
  });
});
