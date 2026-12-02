import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';

import { RecipesPage } from './recipes-page';
import { RecipeData } from '../data/recipe-data';
import { WorkspaceService } from '../../../core/workspace/workspace-service';

/**
 * Regression (Issue #38, Praxisbetrieb): Die Seite zeigte **immer** den
 * Fehlerzustand „Die Rezepte konnten nicht geladen werden." — auch dann, wenn
 * das Backend die Rezepte geliefert hatte.
 *
 * <p>Ursache: \`httpResource.error()\` liefert \`undefined\`, wenn kein Fehler
 * vorliegt. Der Vergleich \`error() !== null\` war damit **wahr** — die Seite
 * hielt die geladenen Daten für einen Fehler. Der Test prüft deshalb die Seite
 * mit der **echten** Datenquelle: die Antwort 200 mit Daten muss die Liste
 * zeigen, nicht den Fehler.
 */
describe('RecipesPage mit echter Datenquelle', () => {
  let fixture: ComponentFixture<RecipesPage>;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [RecipesPage],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        RecipeData,
        { provide: Router, useValue: { navigate: () => Promise.resolve(true) } },
      ],
    });
    httpMock = TestBed.inject(HttpTestingController);
    TestBed.inject(WorkspaceService).currentHouseholdId.set(4);
  });

  it('zeigt die Rezepte, wenn die API 200 mit Daten antwortet', async () => {
    fixture = TestBed.createComponent(RecipesPage);
    fixture.detectChanges();

    httpMock
      .expectOne('/api/households/4/recipes')
      .flush([
        {
          id: 1,
          title: 'Spaghetti alla carbonara',
          sourceUrl: 'https://de.wikipedia.org/wiki/Carbonara',
          baseServings: 4,
          activeMinutes: 20,
          totalMinutes: 35,
          categories: ['GROCERIES'],
          totalPrice: 13,
        },
      ]);
    await fixture.whenStable();
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Spaghetti alla carbonara');
    expect(text).not.toContain('Die Rezepte konnten nicht geladen werden.');
  });

  it('zeigt den Fehlerzustand, wenn die API 500 antwortet', async () => {
    fixture = TestBed.createComponent(RecipesPage);
    fixture.detectChanges();

    httpMock
      .expectOne('/api/households/4/recipes')
      .flush('kaputt', { status: 500, statusText: 'Serverfehler' });
    await fixture.whenStable();
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Die Rezepte konnten nicht geladen werden.');
  });

  it('zeigt eine Rezept ohne Webquelle ohne Fehler (Issue #45)', async () => {
    fixture = TestBed.createComponent(RecipesPage);
    fixture.detectChanges();

    httpMock
      .expectOne('/api/households/4/recipes')
      .flush([
        {
          id: 1,
          title: 'Linsencurry',
          sourceUrl: null,
          baseServings: 4,
          activeMinutes: 20,
          totalMinutes: 45,
          categories: ['PRODUCE'],
          totalPrice: 13,
        },
      ]);
    await fixture.whenStable();
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Linsencurry');
    expect(text).toContain('Ohne Webquelle');
    expect(text).not.toContain('null');
    expect(text).not.toContain('Die Rezepte konnten nicht geladen werden.');
  });
});
