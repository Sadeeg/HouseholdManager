import { ChangeDetectionStrategy, Component, input, output, signal } from '@angular/core';

import { RECIPE_CATEGORY_LABELS, Recipe, RecipeIngredient, formatSource } from '../model/recipe.model';
import { formatAmount, formatCount, formatDate, formatEuro } from '../model/format.model';

/**
 * Dumb Component (UI-Schicht): die Detailanzeige eines Rezepts.
 *
 * Zutaten (Menge, Preis, Abteilung), Basisportionen, Zeiten, Quellhinweise und
 * die eigenen Notizen. Das Component kennt kein Backend — die Notiz wird per
 * Output gemeldet, das Löschen des Rezepts ebenfalls.
 */
@Component({
  selector: 'app-recipe-detail',
  template: `
    <div class="mp-stack">
      <div>
        <h3 class="mp-section-title">{{ recipe().title }}</h3>
        <p class="mp-list__meta">
          {{ formatCount(recipe().baseServings) }} Portionen ·
          {{ formatCount(recipe().activeMinutes) }} min aktiv ·
          {{ formatCount(recipe().totalMinutes) }} min gesamt
        </p>
        <p class="mp-list__meta">{{ formatSource(recipe().sourceUrl) }}</p>
      </div>

      @if (recipe().sourceHint) {
        <div>
          <p class="mp-label">Hinweise der Quelle</p>
          <p class="mp-hint">{{ recipe().sourceHint }}</p>
        </div>
      }

      <div>
        <p class="mp-label">Zutaten</p>
        @if (recipe().ingredients.length === 0) {
          <p class="mp-empty">Für dieses Rezept sind keine Zutaten hinterlegt.</p>
        } @else {
          <table class="mp-table">
            <thead>
              <tr>
                <th scope="col">Zutat</th>
                <th scope="col">Menge</th>
                <th scope="col">Abteilung</th>
                <th scope="col" class="mp-num">Preis</th>
              </tr>
            </thead>
            <tbody>
              @for (ingredient of recipe().ingredients; track $index) {
                <tr>
                  <td>
                    {{ ingredient.name }}
                    @if (ingredient.note) {
                      <span class="mp-hint"> — {{ ingredient.note }}</span>
                    }
                  </td>
                  <td class="mp-mono">{{ amountOf(ingredient) }}</td>
                  <td>{{ categoryLabel(ingredient) }}</td>
                  <td class="mp-num">{{ formatEuro(ingredient.price) }}</td>
                </tr>
              }
            </tbody>
          </table>
        }
      </div>

      <div>
        <p class="mp-label">Notizen</p>
        @if (recipe().notes.length === 0) {
          <p class="mp-empty">Noch keine eigene Notiz zu diesem Gericht.</p>
        } @else {
          <ul class="mp-list">
            @for (note of recipe().notes; track note.id) {
              <li class="mp-list__item">
                <div>
                  <p>{{ note.text }}</p>
                  <p class="mp-list__meta">{{ formatDate(note.createdAt.slice(0, 10)) }}</p>
                </div>
              </li>
            }
          </ul>
        }
        <div class="mp-row">
          <div class="mp-field mp-field--grow">
            <label for="recipe-note">Neue Notiz</label>
            <input
              id="recipe-note"
              class="hm-input"
              [value]="noteDraft()"
              (input)="onNoteInput($event)"
              placeholder="Eigene Notiz zum Gericht"
            />
          </div>
          <button type="button" class="hm-button hm-button--secondary" [disabled]="!noteDraft().trim()" (click)="submitNote()">
            Notiz speichern
          </button>
        </div>
      </div>

      <div class="mp-actions">
        <button type="button" class="hm-button hm-button--danger" (click)="deleteRequested.emit()">
          Rezept löschen
        </button>
      </div>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RecipeDetail {
  readonly recipe = input.required<Recipe>();

  readonly noteAdded = output<string>();
  readonly deleteRequested = output<void>();

  /** Der Notizentwurf — leer nach dem Speichern. */
  protected readonly noteDraft = signal('');

  protected readonly formatEuro = formatEuro;
  protected readonly formatDate = formatDate;
  protected readonly formatCount = formatCount;
  protected readonly formatSource = formatSource;

  protected amountOf(ingredient: RecipeIngredient): string {
    const amount = formatAmount(ingredient.amount);
    if (ingredient.unit === null || ingredient.unit === '') {
      return amount;
    }
    return `${amount} ${ingredient.unit}`;
  }

  protected categoryLabel(ingredient: RecipeIngredient): string {
    return ingredient.category === null ? '—' : RECIPE_CATEGORY_LABELS[ingredient.category];
  }

  protected onNoteInput(event: Event): void {
    this.noteDraft.set((event.target as HTMLInputElement).value);
  }

  protected submitNote(): void {
    const text = this.noteDraft().trim();
    if (text === '') {
      return;
    }
    this.noteAdded.emit(text);
    this.noteDraft.set('');
  }
}
