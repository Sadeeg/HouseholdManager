import { ChangeDetectionStrategy, Component, input, output, signal } from '@angular/core';
import { FormField, form, maxLengthError, required, submit, validate } from '@angular/forms/signals';

import { RECIPE_CATEGORIES, RECIPE_CATEGORY_LABELS, RecipeCategory } from '../model/recipe.model';
import {
  SHOPPING_ITEM_NAME_MAX_LENGTH,
  SHOPPING_ITEM_UNIT_MAX_LENGTH,
  ShoppingListItemDraft,
} from '../model/shopping-list.model';

/**
 * Dumb Component (UI-Schicht): der eigene Einkaufsartikel (AC41, AC46).
 *
 * Die Bezeichnung ist Pflicht — ohne Bezeichnung lehnt das Backend den
 * Artikel ab (400). Das Formular meldet den fehlenden Namen selbst, damit der
 * Nutzer den Grund vor dem Absenden sieht.
 */
@Component({
  selector: 'app-shopping-list-item-form',
  imports: [FormField],
  template: `
    <form class="mp-stack" (submit)="save(); $event.preventDefault()">
      <div class="mp-field-grid">
        <div class="mp-field">
          <label for="own-name">Bezeichnung <span aria-hidden="true">*</span></label>
          <input
            id="own-name"
            class="hm-input"
            [class.hm-input--invalid]="nameField().invalid() && nameField().touched()"
            [formField]="form.name"
            aria-describedby="own-name-error"
          />
          @if (nameField().invalid() && nameField().touched()) {
            <p id="own-name-error" class="mp-field-error" role="alert">
              {{ nameField().errors()[0]?.message }}
            </p>
          }
        </div>

        <div class="mp-field">
          <label for="own-amount">Menge</label>
          <input id="own-amount" class="hm-input" type="number" [formField]="form.amount" />
        </div>

        <div class="mp-field">
          <label for="own-unit">Einheit</label>
          <input id="own-unit" class="hm-input" [formField]="form.unit" />
        </div>

        <div class="mp-field">
          <label for="own-price">Preis</label>
          <input id="own-price" class="hm-input" type="number" [formField]="form.price" />
        </div>

        <div class="mp-field">
          <label for="own-category">Abteilung</label>
          <select id="own-category" class="hm-input" [formField]="form.category">
            @for (category of categories; track category) {
              <option [value]="category">{{ categoryLabels[category] }}</option>
            }
          </select>
        </div>
      </div>

      <div class="mp-actions">
        <button type="submit" class="hm-button hm-button--primary" [disabled]="busy()">
          @if (busy()) {
            Wird gespeichert …
          } @else {
            Artikel hinzufügen
          }
        </button>
      </div>
    </form>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ShoppingListItemForm {
  /** True, solange das Speichern läuft. */
  readonly busy = input<boolean>(false);

  readonly added = output<ShoppingListItemDraft>();

  protected readonly model = signal({
    name: '',
    amount: '',
    unit: '',
    price: '',
    category: 'PRODUCE' as RecipeCategory,
  });

  protected readonly form = form(this.model, (schema) => {
    required(schema.name, { message: 'Die Bezeichnung fehlt.' });
    validate(schema.name, ({ value }) => {
      const text = typeof value() === 'string' ? value().trim() : '';
      if (text.length <= SHOPPING_ITEM_NAME_MAX_LENGTH) {
        return undefined;
      }
      return maxLengthError(SHOPPING_ITEM_NAME_MAX_LENGTH, {
        message: `Die Bezeichnung darf höchstens ${SHOPPING_ITEM_NAME_MAX_LENGTH} Zeichen lang sein.`,
      });
    });
    validate(schema.unit, ({ value }) => {
      const text = typeof value() === 'string' ? value().trim() : '';
      if (text.length <= SHOPPING_ITEM_UNIT_MAX_LENGTH) {
        return undefined;
      }
      return maxLengthError(SHOPPING_ITEM_UNIT_MAX_LENGTH, {
        message: `Die Einheit darf höchstens ${SHOPPING_ITEM_UNIT_MAX_LENGTH} Zeichen lang sein.`,
      });
    });
  });

  protected readonly nameField = this.form.name;

  protected readonly categories = RECIPE_CATEGORIES;
  protected readonly categoryLabels = RECIPE_CATEGORY_LABELS;

  protected save(): void {
    submit(this.form, async () => {
      const model = this.model();
      this.added.emit({
        name: model.name.trim(),
        amount: toNumber(model.amount),
        unit: model.unit.trim() === '' ? null : model.unit.trim(),
        price: toNumber(model.price),
        category: model.category,
      });
      this.model.set({ name: '', amount: '', unit: '', price: '', category: model.category });
    });
  }
}

/** Wandelt eine Eingabe in eine Zahl — leer heißt „kein Wert". */
function toNumber(value: string): number | null {
  const text = value.trim();
  if (text === '') {
    return null;
  }
  const parsed = Number(text);
  return Number.isFinite(parsed) ? parsed : null;
}
