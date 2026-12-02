import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, RouterOutlet, provideRouter } from '@angular/router';

import { MEAL_PLANNING_ROUTES } from '../routes';
import { Recipe } from '../model/recipe.model';
import { WorkspaceService } from '../../../core/workspace/workspace-service';

/**
 * Regression (Issue #38): Die Rezeptdetailseite blieb **leer** — sie zeigte
 * nur „Zurück zu den Rezepten". Es ging keine einzige Anfrage raus.
 *
 * <p>Ursache: Der route-scoped Provider der Route `rezepte/:recipeId` liegt
 * **unterhalb** des Outlet-Injektoren. `ActivatedRoute` ist aber nur dort (und
 * in der Root-Route) an eine Route gebunden — der Data-Service sah deshalb die
 * **Root**-Route ohne Parameter. Die Kennung blieb `null`, die URL der
 * Ressource `undefined`, der `httpResource` blieb untätig: kein Laden, kein
 * Fehler, kein Rezept.
 *
 * <p>Der Test rendert die Seite mit der **echten** Datenquelle über den
 * echten Router (die echten Feature-Routen): nur so zeigt sich, dass die
 * Anfrage wirklich rausgeht. Ein Test mit einem Attrappen-Data-Service findet
 * den Fehler nicht — dort ist der Zustand per Attrappe gesetzt.
 */
@Component({
  selector: 'app-recipe-detail-host',
  imports: [RouterOutlet],
  template: '<router-outlet />',
})
class RecipeDetailHost {}

describe('Rezeptdetailseite mit echter Datenquelle', () => {
  let fixture: ComponentFixture<RecipeDetailHost>;
  let httpMock: HttpTestingController;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [RecipeDetailHost],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        // Die echten Feature-Routen — die Route `rezepte/:recipeId` bringt
        // ihren route-scoped Data-Service selbst mit.
        provideRouter([{ path: 'essenplanung', children: MEAL_PLANNING_ROUTES }]),
      ],
    });
    httpMock = TestBed.inject(HttpTestingController);
    TestBed.inject(WorkspaceService).currentHouseholdId.set(4);

    fixture = TestBed.createComponent(RecipeDetailHost);
    fixture.detectChanges();
    await TestBed.inject(Router).navigateByUrl('/essenplanung/rezepte/8');
    fixture.detectChanges();
  });

  it('zeigt den Ladezustand, solange die Antwort fehlt', () => {
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Rezept wird geladen');
  });

  it('lädt das Rezept der Route nach und zeigt es', async () => {
    httpMock.expectOne('/api/households/4/recipes/8').flush({
      id: 8,
      sourceUrl: 'https://de.wikipedia.org/wiki/Linsencurry',
      title: 'Linsencurry',
      baseServings: 4,
      activeMinutes: 20,
      totalMinutes: 45,
      sourceHint: 'Zutaten halbieren für zwei Portionen.',
      ingredients: [
        {
          id: 1,
          name: 'Rote Linsen',
          amount: 250,
          unit: 'g',
          note: null,
          price: 1.99,
          category: 'GROCERIES',
        },
      ],
      notes: [],
      createdAt: '2026-01-01T10:00:00Z',
    });
    await fixture.whenStable();
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Linsencurry');
    expect(text).toContain('Rote Linsen');
  });

  it('zeigt ein Rezept ohne Webquelle ohne "null" (Issue #45)', async () => {
    httpMock.expectOne('/api/households/4/recipes/8').flush({
      id: 8,
      sourceUrl: null,
      title: 'Linsencurry',
      baseServings: 4,
      activeMinutes: 20,
      totalMinutes: 45,
      sourceHint: null,
      ingredients: [],
      notes: [],
      createdAt: '2026-01-01T10:00:00Z',
    });
    await fixture.whenStable();
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Linsencurry');
    expect(text).toContain('Ohne Webquelle');
    expect(text).not.toContain('null');
  });

  it('zeigt den Fehlerzustand, wenn die API 500 antwortet', async () => {
    httpMock
      .expectOne('/api/households/4/recipes/8')
      .flush('kaputt', { status: 500, statusText: 'Serverfehler' });
    await fixture.whenStable();
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Das Rezept konnte nicht geladen werden.');
  });

  it('lädt ein anderes Rezept nach, wenn die Route wechselt', async () => {
    httpMock.expectOne('/api/households/4/recipes/8').flush(recipe(8, 'Linsencurry'));
    await fixture.whenStable();
    fixture.detectChanges();

    await TestBed.inject(Router).navigateByUrl('/essenplanung/rezepte/9');
    fixture.detectChanges();

    httpMock.expectOne('/api/households/4/recipes/9').flush(recipe(9, 'Kartoffelauflauf'));
    await fixture.whenStable();
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Kartoffelauflauf');
    expect(text).not.toContain('Linsencurry');
  });
});

/** Ein Rezept als Antwort der API. */
function recipe(id: number, title: string): Recipe {
  return {
    id,
    sourceUrl: `https://de.example/${id}`,
    title,
    baseServings: 4,
    activeMinutes: 20,
    totalMinutes: 45,
    sourceHint: null,
    ingredients: [],
    notes: [],
    createdAt: '2026-01-01T10:00:00Z',
  };
}
