import {
  ChangeDetectionStrategy,
  Component,
  effect,
  input,
  output,
  signal,
} from '@angular/core';
import { FormField, form, maxLengthError, required, submit, validate } from '@angular/forms/signals';

import {
  IngredientProposal,
  RECIPE_CATEGORY_LABELS,
  RecipeImportProposal,
} from '../model/recipe.model';
import { formatAmount, formatEuro } from '../model/format.model';

/**
 * Dumb Component (UI-Schicht): die Importbestätigung — der Vorschlag des
 * Modells zur Prüfung und Korrektur (AC2).
 *
 * Das Component kennt kein Backend: es zeigt den Vorschlag, erlaubt die
 * Korrektur der Angaben und meldet die bestätigten Angaben per Output. Erst
 * nach der Bestätigung wird gespeichert (AC3).
 *
 * „Freigeben" ist erst nach den Korrekturen möglich: der Knopf bleibt
 * gesperrt, solange eine Pflichtangabe fehlt oder unzulässig ist.
 */
@Component({
  selector: 'app-recipe-import-confirm',
  imports: [FormField],
  template: `
    <div class="mp-stack">
      <p class="mp-hint">
        Prüfe die Vorschläge und korrigiere sie, wenn etwas fehlt. Erst danach kannst du das
        Rezept freigeben.
      </p>

      <div class="mp-field-grid">
        <div class="mp-field">
          <label for="import-title">Titel <span aria-hidden="true">*</span></label>
          <input
            id="import-title"
            class="hm-input"
            [class.hm-input--invalid]="titleField().invalid() && titleField().touched()"
            [formField]="form.title"
            aria-describedby="import-title-error"
          />
          @if (titleField().invalid() && titleField().touched()) {
            <p id="import-title-error" class="mp-field-error" role="alert">
              {{ titleField().errors()[0]?.message }}
            </p>
          }
        </div>

        <div class="mp-field">
          <label for="import-servings">Basisportionen</label>
          <input id="import-servings" class="hm-input" type="number" [formField]="form.baseServings" />
        </div>

        <div class="mp-field">
          <label for="import-active">Aktive Zeit (Minuten)</label>
          <input id="import-active" class="hm-input" type="number" [formField]="form.activeMinutes" />
        </div>

        <div class="mp-field">
          <label for="import-total">Gesamtzeit (Minuten)</label>
          <input id="import-total" class="hm-input" type="number" [formField]="form.totalMinutes" />
        </div>
      </div>

      <div>
        <p class="mp-label">Zutaten</p>
        @if (proposal().ingredients.length === 0) {
          <p class="mp-empty">Der Vorschlag nennt keine Zutaten.</p>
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
              @for (ingredient of proposal().ingredients; track $index) {
                <tr>
                  <td>{{ ingredient.name }}</td>
                  <td class="mp-mono">{{ amountOf(ingredient) }}</td>
                  <td>{{ categoryLabel(ingredient) }}</td>
                  <td class="mp-num">{{ formatEuro(ingredient.price) }}</td>
                </tr>
              }
            </tbody>
          </table>
        }
      </div>

      @if (proposal().sourceHint) {
        <div>
          <p class="mp-label">Hinweise der Quelle</p>
          <p class="mp-hint">{{ proposal().sourceHint }}</p>
        </div>
      }

      @if (proposal().hints.length > 0) {
        <div>
          <p class="mp-label">Hinweise</p>
          <ul class="mp-list">
            @for (hint of proposal().hints; track hint) {
              <li class="mp-list__item"><span>{{ hint }}</span></li>
            }
          </ul>
        </div>
      }

      <div class="mp-actions">
        <button type="button" class="hm-button hm-button--primary" [disabled]="busy()" (click)="release()">
          @if (busy()) {
            Wird gespeichert …
          } @else {
            Rezept freigeben
          }
        </button>
        <button
          type="button"
          class="hm-button hm-button--secondary"
          [disabled]="busy()"
          (click)="cancelled.emit()"
        >
          Abbrechen
        </button>
      </div>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RecipeImportConfirm {
  /** Der Vorschlag des Modells zur Bestätigung. */
  readonly proposal = input.required<RecipeImportProposal>();
  /** True, solange das Speichern läuft. */
  readonly busy = input<boolean>(false);

  /** Die bestätigten und korrigierten Angaben. */
  readonly confirmed = output<{
    readonly title: string;
    readonly baseServings: number;
    readonly activeMinutes: number;
    readonly totalMinutes: number;
  }>();
  readonly cancelled = output<void>();

  protected readonly model = signal({ title: '', baseServings: 0, activeMinutes: 0, totalMinutes: 0 });

  protected readonly form = form(this.model, (schema) => {
    required(schema.title, { message: 'Der Titel fehlt.' });
    validate(schema.title, ({ value }) => {
      const text = typeof value() === 'string' ? value().trim() : '';
      if (text.length <= 300) {
        return undefined;
      }
      return maxLengthError(300, { message: 'Der Titel ist zu lang.' });
    });
  });

  protected readonly titleField = this.form.title;

  protected readonly formatEuro = formatEuro;

  constructor() {
    // Der Vorschlag füllt die Felder — die Korrektur beginnt bei den Werten
    // des Modells (AC2), nicht bei leeren Feldern.
    effect(() => {
      const proposal = this.proposal();
      this.model.set({
        title: proposal.title ?? '',
        baseServings: proposal.baseServings ?? 0,
        activeMinutes: proposal.activeMinutes ?? 0,
        totalMinutes: proposal.totalMinutes ?? 0,
      });
    });
  }

  protected amountOf(ingredient: IngredientProposal): string {
    const amount = formatAmount(ingredient.amount);
    if (ingredient.unit === null || ingredient.unit === '') {
      return amount;
    }
    return `${amount} ${ingredient.unit}`;
  }

  protected categoryLabel(ingredient: IngredientProposal): string {
    return ingredient.category === null ? '—' : RECIPE_CATEGORY_LABELS[ingredient.category];
  }

  protected release(): void {
    submit(this.form, async () => {
      const model = this.model();
      this.confirmed.emit({
        title: model.title.trim(),
        baseServings: model.baseServings,
        activeMinutes: model.activeMinutes,
        totalMinutes: model.totalMinutes,
      });
    });
  }
}
