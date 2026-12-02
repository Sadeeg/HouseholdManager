import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { Router } from '@angular/router';

import { RecipesPage } from './recipes-page';
import { RecipeData } from '../data/recipe-data';
import { RecipeImportProposal, RecipeSaveData } from '../model/recipe.model';
import { RecipeImport } from '../ui/recipe-import';
import { RecipeList } from '../ui/recipe-list';

/**
 * AC7: Schlägt das Übernehmen fehl, wird **kein** Rezept gespeichert und die
 * Oberfläche zeigt einen **allgemeinen** Hinweis — ohne den Rohtext des
 * Modells oder der Quelle.
 */
describe('RecipesPage', () => {
  let proposeError: unknown = null;
  const saved: RecipeSaveData[] = [];

  beforeEach(() => {
    proposeError = null;
    saved.length = 0;

    const recipeData = {
      recipes: {
        value: () => [],
        isLoading: () => false,
        error: () => null,
        reload: () => undefined,
      },
      onEnter: () => undefined,
      reload: () => undefined,
      proposeImport: async (sourceUrl: string): Promise<RecipeImportProposal> => {
        if (proposeError !== null) {
          throw proposeError;
        }
        return {
          sourceUrl,
          title: 'Kartoffelauflauf',
          baseServings: 4,
          activeMinutes: 30,
          totalMinutes: 75,
          sourceHint: null,
          ingredients: [],
          hints: [],
        };
      },
      save: async (data: RecipeSaveData) => {
        saved.push(data);
        return {
          id: 1,
          sourceUrl: data.sourceUrl,
          title: data.title,
          baseServings: data.baseServings,
          activeMinutes: data.activeMinutes,
          totalMinutes: data.totalMinutes,
          sourceHint: null,
          ingredients: [],
          notes: [],
          createdAt: '2026-03-02T10:00:00Z',
        };
      },
    };

    TestBed.configureTestingModule({
      imports: [RecipesPage],
      providers: [
        { provide: RecipeData, useValue: recipeData },
        { provide: Router, useValue: { navigate: () => Promise.resolve(true) } },
      ],
    });
  });

  async function render(): Promise<ComponentFixture<RecipesPage>> {
    const fixture = TestBed.createComponent(RecipesPage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture;
  }

  /** Öffnet den Importabschnitt über die Liste. */
  function openImport(fixture: ComponentFixture<RecipesPage>): void {
    const list = fixture.debugElement.query(By.directive(RecipeList));
    list.componentInstance.importRequested.emit();
    fixture.detectChanges();
  }

  /** Trägt die URL ein und bittet um den Vorschlag. */
  async function requestProposal(fixture: ComponentFixture<RecipesPage>): Promise<void> {
    const input = fixture.debugElement.query(By.directive(RecipeImport))
      .nativeElement.querySelector('#import-url') as HTMLInputElement;
    input.value = 'https://example.org/auflauf';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    const button = fixture.nativeElement.querySelector('button') as HTMLButtonElement;
    button.click();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  it('shows a general hint when the import fails and saves nothing', async () => {
    proposeError = new HttpErrorResponse({ status: 503, statusText: 'Service Unavailable' });
    const fixture = await render();
    openImport(fixture);

    await requestProposal(fixture);

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Das Modell ist gerade nicht erreichbar oder hat zu lange gebraucht.');
    // Kein Rezept gespeichert — der Fehler kommt vor dem Speichern.
    expect(saved).toHaveLength(0);
  });

  it('names the duplicate source when the recipe already exists', async () => {
    proposeError = new HttpErrorResponse({ status: 409, statusText: 'Conflict' });
    const fixture = await render();
    openImport(fixture);

    await requestProposal(fixture);

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Diese Quell-URL ist bereits gespeichert.');
    expect(saved).toHaveLength(0);
  });
});
