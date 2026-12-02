import { ChangeDetectionStrategy, Component, input, output, signal } from '@angular/core';
import { FormField, form, maxLengthError, required, submit, validate } from '@angular/forms/signals';

import { RECIPE_URL_MAX_LENGTH, isUsableSourceUrl } from '../model/recipe.model';

/**
 * Dumb Component (UI-Schicht): die Quell-URL für den Rezeptimport (AC1).
 *
 * Das Component kennt kein Backend: die URL wird per Output gemeldet. Die
 * Pflichtangabe und die Grenze werden als Formular geprüft — die URL muss
 * http(s) nennen, sonst ist es keine Quelle (AC7).
 */
@Component({
  selector: 'app-recipe-import',
  imports: [FormField],
  template: `
    <div class="mp-stack">
      <div class="mp-field">
        <label for="import-url">Quell-URL <span aria-hidden="true">*</span></label>
        <input
          id="import-url"
          class="hm-input"
          [class.hm-input--invalid]="urlField().invalid() && urlField().touched()"
          [formField]="form.url"
          placeholder="https://example.com/rezepte/…"
          aria-describedby="import-url-hint import-url-error"
        />
        <p id="import-url-hint" class="mp-hint">
          Die Adresse der Rezeptseite. Der Vorschlag wird erst nach der Prüfung übernommen.
        </p>
        @if (urlField().invalid() && urlField().touched()) {
          <p id="import-url-error" class="mp-field-error" role="alert">
            {{ urlField().errors()[0]?.message }}
          </p>
        }
      </div>

      <div class="mp-actions">
        <button type="button" class="hm-button hm-button--primary" [disabled]="busy()" (click)="submit()">
          @if (busy()) {
            Wird geladen …
          } @else {
            Vorschlag laden
          }
        </button>
        <button type="button" class="hm-button hm-button--secondary" [disabled]="busy()" (click)="cancelled.emit()">
          Abbrechen
        </button>
      </div>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RecipeImport {
  /** True, solange der Vorschlag geladen wird. */
  readonly busy = input<boolean>(false);

  readonly importRequested = output<string>();
  readonly cancelled = output<void>();

  protected readonly model = signal({ url: '' });

  protected readonly form = form(this.model, (schema) => {
    required(schema.url, { message: 'Die Quell-URL fehlt.' });
    validate(schema.url, ({ value }) => {
      const text = typeof value() === 'string' ? value().trim() : '';
      if (text.length <= RECIPE_URL_MAX_LENGTH && (text === '' || isUsableSourceUrl(text))) {
        return undefined;
      }
      if (text.length > RECIPE_URL_MAX_LENGTH) {
        return maxLengthError(RECIPE_URL_MAX_LENGTH, {
          message: `Die Quell-URL darf höchstens ${RECIPE_URL_MAX_LENGTH} Zeichen lang sein.`,
        });
      }
      return { kind: 'url', message: 'Die Adresse beginnt nicht mit http:// oder https://.' };
    });
  });

  protected readonly urlField = this.form.url;

  protected submit(): void {
    submit(this.form, async () => {
      this.importRequested.emit(this.model().url.trim());
    });
  }
}
