import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core';

import {
  RECIPE_CATEGORIES,
  RECIPE_CATEGORY_LABELS,
  RecipeCategory,
  RecipeSummary,
  filterRecipes,
  formatSource,
} from '../model/recipe.model';
import { formatCount, formatEuro } from '../model/format.model';

/**
 * Dumb Component (UI-Schicht): die Rezeptliste mit Suche und Abteilungsfilter.
 *
 * Das Component kennt kein Backend: die Rezepte kommen per Input. Suchtext und
 * Abteilung sind Darstellungszustand der Liste — die sichtbare Menge entsteht
 * aus der reinen Funktion `filterRecipes` im Modell, nicht aus einer Kopie der
 * Serverdaten (AC6).
 */
@Component({
  selector: 'app-recipe-list',
  template: `
    <div class="mp-row">
      <div class="mp-field mp-field--grow">
        <label for="recipe-search">Suche</label>
        <input
          id="recipe-search"
          class="hm-input"
          type="search"
          [value]="search()"
          (input)="onSearch($event)"
          placeholder="Titel oder Quell-URL"
        />
      </div>

      <div class="mp-field">
        <label for="recipe-category">Abteilung</label>
        <select id="recipe-category" class="hm-input" [value]="category() ?? ''" (change)="onCategory($event)">
          <option value="">Alle Abteilungen</option>
          @for (option of categories; track option) {
            <option [value]="option">{{ categoryLabels[option] }}</option>
          }
        </select>
      </div>

      <button type="button" class="hm-button hm-button--primary" (click)="importRequested.emit()">
        Rezept übernehmen
      </button>
    </div>

    @if (empty()) {
      <p class="mp-empty" role="status">
        Noch keine Rezepte. Übernimm ein Rezept über eine Quell-URL, um mit der Planung zu beginnen.
      </p>
    } @else if (visible().length === 0) {
      <p class="mp-empty" role="status">
        Keine Rezepte passen zur Suche. Ändere den Suchtext oder die Abteilung.
      </p>
    } @else {
      <ul class="mp-list">
        @for (recipe of visible(); track recipe.id) {
          <li class="mp-list__item">
            <div>
              <p class="mp-list__title">
                <button type="button" class="hm-link-action" (click)="recipeSelected.emit(recipe.id)">
                  {{ recipe.title }}
                </button>
              </p>
              <p class="mp-list__meta">
                {{ formatCount(recipe.baseServings) }} Portionen ·
                {{ formatCount(recipe.activeMinutes) }} min aktiv ·
                {{ formatCount(recipe.totalMinutes) }} min gesamt ·
                {{ formatEuro(recipe.totalPrice) }}
              </p>
              <p class="mp-list__meta">{{ formatSource(recipe.sourceUrl) }}</p>
            </div>
            <div class="mp-actions">
              @for (entry of recipe.categories; track entry) {
                <span class="hm-badge hm-badge--neutral">{{ categoryLabels[entry] }}</span>
              }
              <button type="button" class="hm-button hm-button--secondary" (click)="recipeSelected.emit(recipe.id)">
                Ansehen
              </button>
            </div>
          </li>
        }
      </ul>
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RecipeList {
  /** Alle Rezepte des Haushalts — die Liste filtert daraus ihre Sicht. */
  readonly recipes = input.required<readonly RecipeSummary[]>();
  /** True, wenn der Haushalt noch gar keine Rezepte hat. */
  readonly empty = input<boolean>(false);

  readonly recipeSelected = output<number>();
  readonly importRequested = output<void>();

  /** Der Suchtext der Liste (AC6). */
  protected readonly search = signal('');
  /** Die gewählte Abteilung — null bedeutet „alle Abteilungen". */
  protected readonly category = signal<RecipeCategory | null>(null);

  /** Die Rezepte, die der aktuellen Suche und Abteilung entsprechen. */
  protected readonly visible = computed(() =>
    filterRecipes(this.recipes(), this.search(), this.category()),
  );

  protected readonly categories = RECIPE_CATEGORIES;
  protected readonly categoryLabels = RECIPE_CATEGORY_LABELS;

  protected readonly formatCount = formatCount;
  protected readonly formatEuro = formatEuro;
  protected readonly formatSource = formatSource;

  protected onSearch(event: Event): void {
    this.search.set((event.target as HTMLInputElement).value);
  }

  protected onCategory(event: Event): void {
    const value = (event.target as HTMLSelectElement).value;
    this.category.set(value === '' ? null : (value as RecipeCategory));
  }
}
