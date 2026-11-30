import { ChangeDetectionStrategy, Component, input, output, signal } from '@angular/core';
import { FormField, form, maxLengthError, required, submit, validate } from '@angular/forms/signals';

import {
  PANTRY_NAME_MAX_LENGTH,
  PANTRY_UNIT_MAX_LENGTH,
  PantryStock,
  PantryStockDraft,
} from '../model/pantry.model';
import { formatAmount, formatDate } from '../model/format.model';

/**
 * Dumb Component (UI-Schicht): der Vorratsbestand (AC47, AC48).
 *
 * Je Artikel die Bestandsmenge; dazu „Zum Vorrat hinzufügen" und „Verbrauch
 * buchen". Eine Verbrauchsbuchung über den Bestand lehnt das Backend ab —
 * der Artikel wird dabei benannt.
 *
 * Das Component kennt kein Backend: der Bestand kommt per Input, die Aktionen
 * gehen per Output heraus.
 */
@Component({
  selector: 'app-pantry',
  imports: [FormField],
  template: `
    <div class="mp-stack">
      <section class="mp-card">
        <h3 class="mp-section-title">Bestand</h3>
        @if (stocks().length === 0) {
          <p class="mp-empty">Der Vorrat ist leer. Füge einen Artikel hinzu.</p>
        } @else {
          <ul class="mp-list">
            @for (stock of stocks(); track stock.id) {
              <li class="mp-list__item">
                <div>
                  <p class="mp-list__title">{{ stock.name }}</p>
                  <p class="mp-list__meta">
                    {{ amountOf(stock) }} · zuletzt geändert {{ formatDate(stock.updatedAt.slice(0, 10)) }}
                  </p>
                </div>
                <div class="mp-row">
                  <div class="mp-field">
                    <label [attr.for]="'consume-' + stock.id">Verbrauch</label>
                    <input
                      [id]="'consume-' + stock.id"
                      class="hm-input mp-input--number"
                      type="number"
                      min="0"
                      step="any"
                      [value]="consumptionDrafts()[stock.id] ?? ''"
                      (input)="onConsumptionInput(stock.id, $event)"
                    />
                  </div>
                  <button
                    type="button"
                    class="hm-button hm-button--secondary"
                    [disabled]="busy()"
                    (click)="consumeRequested.emit({ stock, amount: consumptionOf(stock) })"
                  >
                    Verbrauch buchen
                  </button>
                </div>
              </li>
            }
          </ul>
        }
      </section>

      <section class="mp-card">
        <h3 class="mp-section-title">Zum Vorrat hinzufügen</h3>
        <form class="mp-stack" (submit)="add(); $event.preventDefault()">
          <div class="mp-field-grid">
            <div class="mp-field">
              <label for="stock-name">Artikel <span aria-hidden="true">*</span></label>
              <input
                id="stock-name"
                class="hm-input"
                [class.hm-input--invalid]="nameField().invalid() && nameField().touched()"
                [formField]="form.name"
                aria-describedby="stock-name-error"
              />
              @if (nameField().invalid() && nameField().touched()) {
                <p id="stock-name-error" class="mp-field-error" role="alert">
                  {{ nameField().errors()[0]?.message }}
                </p>
              }
            </div>

            <div class="mp-field">
              <label for="stock-amount">Menge</label>
              <input id="stock-amount" class="hm-input" type="number" [formField]="form.amount" />
            </div>

            <div class="mp-field">
              <label for="stock-unit">Einheit</label>
              <input id="stock-unit" class="hm-input" [formField]="form.unit" />
            </div>
          </div>

          <div class="mp-actions">
            <button type="submit" class="hm-button hm-button--primary" [disabled]="busy()">
              @if (busy()) {
                Wird gespeichert …
              } @else {
                Hinzufügen
              }
            </button>
          </div>
        </form>
      </section>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Pantry {
  /** Der Bestand des Haushalts. */
  readonly stocks = input.required<readonly PantryStock[]>();
  /** True, solange eine Aktion läuft. */
  readonly busy = input<boolean>(false);

  readonly added = output<PantryStockDraft>();
  readonly consumeRequested = output<{ stock: PantryStock; amount: number }>();

  protected readonly model = signal({ name: '', amount: '', unit: '' });

  protected readonly form = form(this.model, (schema) => {
    required(schema.name, { message: 'Der Artikelname fehlt.' });
    validate(schema.name, ({ value }) => {
      const text = typeof value() === 'string' ? value().trim() : '';
      if (text.length <= PANTRY_NAME_MAX_LENGTH) {
        return undefined;
      }
      return maxLengthError(PANTRY_NAME_MAX_LENGTH, {
        message: `Der Artikelname darf höchstens ${PANTRY_NAME_MAX_LENGTH} Zeichen lang sein.`,
      });
    });
    validate(schema.unit, ({ value }) => {
      const text = typeof value() === 'string' ? value().trim() : '';
      if (text.length <= PANTRY_UNIT_MAX_LENGTH) {
        return undefined;
      }
      return maxLengthError(PANTRY_UNIT_MAX_LENGTH, {
        message: `Die Einheit darf höchstens ${PANTRY_UNIT_MAX_LENGTH} Zeichen lang sein.`,
      });
    });
  });

  protected readonly nameField = this.form.name;

  /** Die Verbrauchsmengen je Artikel — der Entwurf der Eingabefelder. */
  protected readonly consumptionDrafts = signal<Record<number, string>>({});

  protected readonly formatAmount = formatAmount;
  protected readonly formatDate = formatDate;

  protected amountOf(stock: PantryStock): string {
    const amount = formatAmount(stock.amount);
    if (stock.unit === null || stock.unit === '') {
      return amount;
    }
    return `${amount} ${stock.unit}`;
  }

  protected onConsumptionInput(stockId: number, event: Event): void {
    const value = (event.target as HTMLInputElement).value;
    this.consumptionDrafts.update((drafts) => ({ ...drafts, [stockId]: value }));
  }

  /** Die gebuchte Verbrauchsmenge — 0, solange nichts eingetragen ist. */
  protected consumptionOf(stock: PantryStock): number {
    const raw = (this.consumptionDrafts()[stock.id] ?? '').trim();
    if (raw === '') {
      return 0;
    }
    const parsed = Number(raw);
    return Number.isFinite(parsed) && parsed > 0 ? parsed : 0;
  }

  protected add(): void {
    submit(this.form, async () => {
      const model = this.model();
      const amount = model.amount.trim() === '' ? null : Number(model.amount);
      this.added.emit({
        name: model.name.trim(),
        amount: amount !== null && Number.isFinite(amount) ? amount : null,
        unit: model.unit.trim() === '' ? null : model.unit.trim(),
      });
      this.model.set({ name: '', amount: '', unit: '' });
    });
  }
}
