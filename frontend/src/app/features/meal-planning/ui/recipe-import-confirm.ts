import {
  ChangeDetectionStrategy,
  Component,
  effect,
  input,
  output,
  signal,
} from '@angular/core';
import {
  FormField,
  applyEach,
  form,
  maxLengthError,
  patternError,
  required,
  submit,
  validate,
} from '@angular/forms/signals';

import {
  ConfirmedIngredient,
  IngredientProposal,
  RECIPE_CATEGORIES,
  RECIPE_CATEGORY_LABELS,
  RecipeCategory,
  RecipeImportProposal,
} from '../model/recipe.model';

/** Die Grenzen des Backends für eine Zutat (Migration `V7__recipe.sql`). */
const UNIT_MAX_LENGTH = 50;

/**
 * Der Entwurf einer Zutat im Formular.
 *
 * <p>Menge und Preis stehen als Text im Entwurf: so lässt sich eine leere
 * Angabe von der Zahl 0 unterscheiden und eine unzulässige Eingabe als
 * Formularfehler melden, statt sie stillschweigend zu übernehmen.
 */
interface IngredientDraft {
  readonly name: string;
  readonly amount: string;
  readonly unit: string;
  readonly category: string;
  readonly price: string;
}

/**
 * Dumb Component (UI-Schicht): die Importbestätigung — der Vorschlag des
 * Modells zur Prüfung und Korrektur (AC2).
 *
 * Das Component kennt kein Backend: es zeigt den Vorschlag, erlaubt die
 * Korrektur der Angaben und meldet die bestätigten Angaben per Output. Erst
 * nach der Bestätigung wird gespeichert (AC3).
 *
 * Korrigierbar sind je Zutat Menge, Einheit, Abteilung und Preis — der Name
 * stammt aus dem Vorschlag. Eine leere Angabe in einem Zahlenfeld bedeutet
 * „unverändert": die Zutat behält dann den Wert des Vorschlags. Eine
 * unzulässige Zahl, eine zu lange Einheit oder eine fehlende Abteilung sperrt
 * das Freigeben, bis der Wert stimmt.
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
        @if (drafts().length === 0) {
          <p class="mp-empty">Der Vorschlag nennt keine Zutaten.</p>
        } @else {
          <table class="mp-table">
            <thead>
              <tr>
                <th scope="col">Zutat</th>
                <th scope="col">Menge</th>
                <th scope="col">Einheit</th>
                <th scope="col">Abteilung</th>
                <th scope="col" class="mp-num">Preis</th>
              </tr>
            </thead>
            <tbody>
              @for (row of form.ingredients; track $index) {
                <tr>
                  <td>{{ row!.name().value() }}</td>
                  <td>
                    <input
                      class="hm-input mp-input--number"
                      [class.hm-input--invalid]="row!.amount().invalid() && row!.amount().touched()"
                      [formField]="row!.amount"
                      [attr.aria-label]="'Menge von ' + row!.name().value()"
                      inputmode="decimal"
                    />
                    @if (row!.amount().invalid() && row!.amount().touched()) {
                      <p class="mp-field-error" role="alert">{{ row!.amount().errors()[0]?.message }}</p>
                    }
                  </td>
                  <td>
                    <input
                      class="hm-input"
                      [class.hm-input--invalid]="row!.unit().invalid() && row!.unit().touched()"
                      [formField]="row!.unit"
                      [attr.aria-label]="'Einheit von ' + row!.name().value()"
                    />
                    @if (row!.unit().invalid() && row!.unit().touched()) {
                      <p class="mp-field-error" role="alert">{{ row!.unit().errors()[0]?.message }}</p>
                    }
                  </td>
                  <td>
                    <select
                      class="hm-input"
                      [class.hm-input--invalid]="row!.category().invalid() && row!.category().touched()"
                      [formField]="row!.category"
                      [attr.aria-label]="'Abteilung von ' + row!.name().value()"
                    >
                      <option value="">— ohne Abteilung —</option>
                      @for (category of categories; track category) {
                        <option [value]="category">{{ categoryLabels[category] }}</option>
                      }
                    </select>
                    @if (row!.category().invalid() && row!.category().touched()) {
                      <p class="mp-field-error" role="alert">{{ row!.category().errors()[0]?.message }}</p>
                    }
                  </td>
                  <td class="mp-num">
                    <input
                      class="hm-input mp-input--number"
                      [class.hm-input--invalid]="row!.price().invalid() && row!.price().touched()"
                      [formField]="row!.price"
                      [attr.aria-label]="'Preis von ' + row!.name().value()"
                      inputmode="decimal"
                    />
                    @if (row!.price().invalid() && row!.price().touched()) {
                      <p class="mp-field-error" role="alert">{{ row!.price().errors()[0]?.message }}</p>
                    }
                  </td>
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
    readonly ingredients: readonly ConfirmedIngredient[];
  }>();
  readonly cancelled = output<void>();

  protected readonly model = signal({
    title: '',
    baseServings: 0,
    activeMinutes: 0,
    totalMinutes: 0,
    ingredients: [] as IngredientDraft[],
  });

  protected readonly form = form(this.model, (schema) => {
    required(schema.title, { message: 'Der Titel fehlt.' });
    validate(schema.title, ({ value }) => {
      const text = typeof value() === 'string' ? value().trim() : '';
      if (text.length <= 300) {
        return undefined;
      }
      return maxLengthError(300, { message: 'Der Titel ist zu lang.' });
    });
    applyEach(schema.ingredients, (ingredient) => {
      validate(ingredient.amount, ({ value }) => numberOrError(value(), 'Die Menge muss eine Zahl sein.'));
      validate(ingredient.unit, ({ value }) => {
        const text = typeof value() === 'string' ? value().trim() : '';
        if (text.length <= UNIT_MAX_LENGTH) {
          return undefined;
        }
        return maxLengthError(UNIT_MAX_LENGTH, {
          message: `Die Einheit darf höchstens ${UNIT_MAX_LENGTH} Zeichen lang sein.`,
        });
      });
      validate(ingredient.price, ({ value }) => numberOrError(value(), 'Der Preis muss eine Zahl sein.'));
    });
  });

  protected readonly titleField = this.form.title;

  protected readonly categories = RECIPE_CATEGORIES;
  protected readonly categoryLabels = RECIPE_CATEGORY_LABELS;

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
        ingredients: proposal.ingredients.map((ingredient) => this.toDraft(ingredient)),
      });
    });
  }

  /** Die Zutaten des Vorschlags als Entwurf — die Zahl als Text. */
  private toDraft(ingredient: IngredientProposal): IngredientDraft {
    return {
      name: ingredient.name,
      amount: ingredient.amount === null ? '' : String(ingredient.amount),
      unit: ingredient.unit ?? '',
      category: ingredient.category ?? '',
      price: ingredient.price === null ? '' : String(ingredient.price),
    };
  }

  /** Die Entwürfe — für die Anzeige, ob der Vorschlag Zutaten nennt. */
  protected drafts(): readonly IngredientDraft[] {
    return this.model().ingredients;
  }

  protected release(): void {
    submit(this.form, async () => {
      const model = this.model();
      const proposal = this.proposal();
      this.confirmed.emit({
        title: model.title.trim(),
        baseServings: model.baseServings,
        activeMinutes: model.activeMinutes,
        totalMinutes: model.totalMinutes,
        ingredients: model.ingredients.map((draft, index) =>
          this.toConfirmed(draft, proposal.ingredients[index]),
        ),
      });
    });
  }

  /**
   * Der bestätigte Auftrag je Zutat — eine leere Angabe bedeutet
   * „unverändert" und übernimmt den Wert des Vorschlags.
   */
  private toConfirmed(draft: IngredientDraft, proposed: IngredientProposal): ConfirmedIngredient {
    return {
      name: draft.name,
      amount: this.numberOrNull(draft.amount) ?? proposed.amount,
      unit: draft.unit.trim() === '' ? proposed.unit : draft.unit.trim(),
      note: proposed.note,
      price: this.numberOrNull(draft.price) ?? proposed.price,
      category: draft.category === '' ? proposed.category : (draft.category as RecipeCategory),
    };
  }

  /** Die Zahl im Entwurf — `null`, wenn das Feld leer ist. */
  private numberOrNull(text: string): number | null {
    const trimmed = text.trim();
    if (trimmed === '') {
      return null;
    }
    const value = Number(trimmed.replace(',', '.'));
    return Number.isFinite(value) ? value : null;
  }
}

/**
 * Die Zahl im Entwurf — leer ist erlaubt (unverändert), alles andere muss
 * eine nichtnegative Zahl sein.
 */
function numberOrError(text: string, message: string) {
  const trimmed = text.trim();
  if (trimmed === '') {
    return undefined;
  }
  if (/^\d+([.,]\d+)?$/.test(trimmed)) {
    return undefined;
  }
  return patternError(/^\d+([.,]\d+)?$/, { message });
}
