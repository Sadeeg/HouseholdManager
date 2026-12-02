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
 * Je Artikel die Bestandsmenge; dazu „Zum Vorrat hinzufügen", „Verbrauch
 * buchen" und „Bestand korrigieren". Eine Verbrauchsbuchung über den Bestand
 * lehnt das Backend ab — der Artikel wird dabei benannt.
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
                <div class="mp-row">
                  <div class="mp-field">
                    <label [attr.for]="'correct-' + stock.id">Sollmenge</label>
                    <input
                      [id]="'correct-' + stock.id"
                      class="hm-input mp-input--number"
                      inputmode="decimal"
                      [value]="correctionDrafts()[stock.id] ?? ''"
                      [attr.aria-invalid]="correctionError(stock.id) !== null"
                      [attr.aria-describedby]="
                        correctionError(stock.id) === null ? null : 'correct-' + stock.id + '-error'
                      "
                      (input)="onCorrectionInput(stock.id, $event)"
                    />
                    @if (correctionError(stock.id); as message) {
                      <p [id]="'correct-' + stock.id + '-error'" class="mp-field-error" role="alert">
                        {{ message }}
                      </p>
                    }
                  </div>
                  <button
                    type="button"
                    class="hm-button hm-button--secondary"
                    [disabled]="busy() || correctionError(stock.id) !== null"
                    (click)="correct(stock)"
                  >
                    Bestand korrigieren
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
  /** Die Korrektur von Hand — die Sollmenge ersetzt den Bestand. */
  readonly correctRequested = output<{ stock: PantryStock; amount: number }>();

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

  /** Die Sollmengen je Artikel — der Entwurf der Korrekturfelder. */
  protected readonly correctionDrafts = signal<Record<number, string>>({});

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

  // --- Die Korrektur von Hand (Scope: „Bestand verändert sich nur über
  // Abhaken, Verbrauchsbuchung und Korrektur") ---------------------------------------

  protected onCorrectionInput(stockId: number, event: Event): void {
    const value = (event.target as HTMLInputElement).value;
    this.correctionDrafts.update((drafts) => ({ ...drafts, [stockId]: value }));
  }

  /**
   * Der Fehler der Korrektur — eine negative Menge ist unzulässig, eine
   * nicht-numerische Eingabe ebenso. Ohne Eingabe gibt es keinen Fehler: das
   * Feld ist dann leer und die Aktion nicht auslösbar.
   *
   * <p>Das Feld ist bewusst ein Textfeld (`inputmode="decimal"`) und kein
   * `type="number"`: bei einer Zahleneingabe verwirft der Browser eine
   * unzulässige Eingabe stillschweigend, und die Fehlermeldung wäre gar nicht
   * erreichbar.
   */
  protected correctionError(stockId: number): string | null {
    const raw = (this.correctionDrafts()[stockId] ?? '').trim();
    if (raw === '') {
      return null;
    }
    const parsed = this.parseAmount(raw);
    if (parsed === null) {
      return 'Die Sollmenge ist keine Zahl.';
    }
    if (parsed < 0) {
      return 'Die Sollmenge darf nicht negativ sein.';
    }
    return null;
  }

  /**
   * Die Zahl der Eingabe — das Komma wird als Dezimaltrenner gelesen. `null`,
   * wenn die Angabe keine Zahl ist.
   */
  private parseAmount(text: string): number | null {
    const trimmed = text.trim();
    if (!/^-?\d+([.,]\d+)?$/.test(trimmed)) {
      return null;
    }
    const parsed = Number(trimmed.replace(',', '.'));
    return Number.isFinite(parsed) ? parsed : null;
  }

  /** Meldet die Korrektur — der Aufrufer führt sie aus. */
  protected correct(stock: PantryStock): void {
    const raw = (this.correctionDrafts()[stock.id] ?? '').trim();
    const parsed = this.parseAmount(raw);
    if (parsed === null || parsed < 0) {
      return;
    }
    this.correctRequested.emit({ stock, amount: parsed });
    this.correctionDrafts.update((drafts) => ({ ...drafts, [stock.id]: '' }));
  }
}
