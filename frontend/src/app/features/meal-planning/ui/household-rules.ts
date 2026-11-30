import { ChangeDetectionStrategy, Component, effect, input, output, signal } from '@angular/core';
import { FormField, form, submit, validate } from '@angular/forms/signals';

import {
  HouseholdRule,
  HouseholdRuleDraft,
  MAX_EXCLUSION_NAME_LENGTH,
  MAX_EXCLUSIONS,
  RULE_LABELS,
  RULE_TYPES,
  RULE_UNITS,
  RuleType,
} from '../model/household-rule.model';

/**
 * Die Zahlwerte der sechs Regelarten mit Zahlenwert.
 *
 * Die Ausschlussliste steht gesondert — sie ist eine Mehrfachauswahl von
 * Zutatennamen, kein Zahlenwert.
 */
export interface HouseholdRuleValues {
  readonly MAX_MEAT_DAYS: string;
  readonly MAX_ACTIVE_MINUTES: string;
  readonly MAX_BUDGET: string;
  readonly REPEAT_DISTANCE: string;
  readonly MIN_FISH_DAYS: string;
  readonly MIN_VEGETARIAN_DAYS: string;
}

/** Die Regelarten mit Zahlenwert in der Reihenfolge der Anzeige. */
export const NUMERIC_RULE_TYPES = RULE_TYPES.filter(
  (type): type is Exclude<RuleType, 'EXCLUDE_INGREDIENT'> => type !== 'EXCLUDE_INGREDIENT',
);

/**
 * Dumb Component (UI-Schicht): die Hausregeln des Haushalts (AC9–AC12).
 *
 * Je Regelart ein Feld: die Ausschlussliste als Mehrfachauswahl von
 * Zutatennamen, die übrigen als Zahlenfelder. Ein Feld ohne Wert heißt: die
 * Regel wirkt nicht — das steht am Feld (AC12).
 *
 * Das Component kennt kein Backend: die Regeln kommen per Input, die
 * gespeicherten Regeln gehen per Output heraus.
 */
@Component({
  selector: 'app-household-rules',
  imports: [FormField],
  template: `
    <div class="mp-stack">
      <p class="mp-hint">
        Jede Regel wirkt nur, wenn sie einen Wert hat. Geänderte Regeln gelten erst für neu erzeugte
        Entwürfe.
      </p>

      <form class="mp-stack" (submit)="save(); $event.preventDefault()">
        <fieldset class="mp-card">
          <legend class="mp-label">Ausgeschlossene Zutaten</legend>
          <p class="mp-hint">Diese Zutaten kommen in keinem Gericht vor.</p>

          <div class="mp-field">
            <label for="rule-exclusion">Zutat hinzufügen</label>
            <div class="mp-row">
              <input
                id="rule-exclusion"
                class="hm-input"
                [value]="exclusionDraft()"
                (input)="onExclusionInput($event)"
                (keydown.enter)="$event.preventDefault(); addExclusion()"
                placeholder="Zutatenname"
              />
              <button
                type="button"
                class="hm-button hm-button--secondary"
                [disabled]="exclusionError() !== null"
                (click)="addExclusion()"
              >
                Hinzufügen
              </button>
            </div>
            @if (exclusionError(); as error) {
              <p class="mp-field-error" role="alert">{{ error }}</p>
            }
          </div>

          @if (exclusions().length === 0) {
            <p class="mp-empty">Keine Zutat ausgeschlossen.</p>
          } @else {
            <ul class="mp-list">
              @for (name of exclusions(); track name) {
                <li class="mp-list__item">
                  <span>{{ name }}</span>
                  <button
                    type="button"
                    class="hm-link-action"
                    [attr.aria-label]="'Ausschluss ' + name + ' entfernen'"
                    (click)="removeExclusion(name)"
                  >
                    ×
                  </button>
                </li>
              }
            </ul>
          }
        </fieldset>

        <fieldset class="mp-card">
          <legend class="mp-label">Grenzen der Hausregeln</legend>

          <div class="mp-field-grid">
            @for (rule of numericRules; track rule.type) {
              <div class="mp-field">
                <label [attr.for]="'rule-' + rule.type">{{ rule.label }}</label>
                <input
                  [id]="'rule-' + rule.type"
                  class="hm-input"
                  type="number"
                  [class.hm-input--invalid]="stateOf(rule.type).invalid() && stateOf(rule.type).touched()"
                  [formField]="fieldOf(rule.type)"
                  [attr.aria-describedby]="'rule-' + rule.type + '-hint'"
                />
                <p [id]="'rule-' + rule.type + '-hint'" class="mp-hint">
                  @if (valueOf(rule.type) === null) {
                    Ohne Wert wirkt diese Regel nicht.
                  } @else {
                    {{ rule.unit }}
                  }
                </p>
                @if (stateOf(rule.type).invalid() && stateOf(rule.type).touched()) {
                  <p class="mp-field-error" role="alert">{{ stateOf(rule.type).errors()[0]?.message }}</p>
                }
              </div>
            }
          </div>
        </fieldset>

        <div class="mp-actions">
          <button type="submit" class="hm-button hm-button--primary" [disabled]="saving()">
            @if (saving()) {
              Wird gespeichert …
            } @else {
              Regeln speichern
            }
          </button>
        </div>
      </form>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class HouseholdRules {
  /** Die gespeicherten Regeln des Haushalts. */
  readonly rules = input.required<readonly HouseholdRule[]>();
  /** True, solange das Speichern läuft. */
  readonly saving = input<boolean>(false);

  readonly saved = output<readonly HouseholdRuleDraft[]>();

  /** Die Zahlwerte je Regelart — leer heißt „kein Wert". */
  protected readonly model = signal<HouseholdRuleValues>({
    MAX_MEAT_DAYS: '',
    MAX_ACTIVE_MINUTES: '',
    MAX_BUDGET: '',
    REPEAT_DISTANCE: '',
    MIN_FISH_DAYS: '',
    MIN_VEGETARIAN_DAYS: '',
  });

  protected readonly form = form(this.model, (schema) => {
    for (const type of NUMERIC_RULE_TYPES) {
      validate(schema[type], ({ value }) => {
        const text = typeof value() === 'string' ? value().trim() : '';
        if (text === '') {
          return undefined;
        }
        const parsed = Number(text);
        if (!Number.isFinite(parsed) || parsed < 0) {
          return { kind: 'number', message: 'Bitte eine Zahl ab 0 eintragen.' };
        }
        return undefined;
      });
    }
  });

  protected readonly exclusions = signal<string[]>([]);
  protected readonly exclusionDraft = signal('');
  protected readonly exclusionError = signal<string | null>(null);

  protected readonly ruleLabels = RULE_LABELS;
  protected readonly ruleUnits = RULE_UNITS;

  protected readonly numericRules = NUMERIC_RULE_TYPES.map((type) => ({
    type,
    label: RULE_LABELS[type],
    unit: RULE_UNITS[type],
  }));

  constructor() {
    // Die gespeicherten Regeln füllen die Felder.
    effect(() => {
      const rules = this.rules();
      const values: Record<string, string> = {};
      for (const type of NUMERIC_RULE_TYPES) {
        const rule = rules.find((candidate) => candidate.ruleType === type);
        values[type] =
          rule?.numericValue === null || rule?.numericValue === undefined
            ? ''
            : String(rule.numericValue);
      }
      this.model.set(values as unknown as HouseholdRuleValues);

      const exclusionRule = rules.find((candidate) => candidate.ruleType === 'EXCLUDE_INGREDIENT');
      this.exclusions.set([...(exclusionRule?.exclusions ?? [])]);
    });
  }

  /** Das Formularfeld einer Regelart — die Bindung an das Eingabefeld. */
  protected fieldOf(type: Exclude<RuleType, 'EXCLUDE_INGREDIENT'>) {
    return this.form[type];
  }

  /** Der Zustand eines Formularfelds — Gültigkeit, Berührung, Fehler. */
  protected stateOf(type: Exclude<RuleType, 'EXCLUDE_INGREDIENT'>) {
    return this.form[type]();
  }

  /** Der aktuelle Wert einer Regelart — null heißt „kein Wert". */
  protected valueOf(type: Exclude<RuleType, 'EXCLUDE_INGREDIENT'>): number | null {
    const text = (this.model()[type] ?? '').trim();
    if (text === '') {
      return null;
    }
    const parsed = Number(text);
    return Number.isFinite(parsed) ? parsed : null;
  }

  protected onExclusionInput(event: Event): void {
    this.exclusionDraft.set((event.target as HTMLInputElement).value);
    this.exclusionError.set(null);
  }

  protected addExclusion(): void {
    const name = this.exclusionDraft().trim();
    if (name === '') {
      return;
    }
    if (name.length > MAX_EXCLUSION_NAME_LENGTH) {
      this.exclusionError.set(
        `Ein Zutatenname darf höchstens ${MAX_EXCLUSION_NAME_LENGTH} Zeichen lang sein.`,
      );
      return;
    }
    if (this.exclusions().length >= MAX_EXCLUSIONS) {
      this.exclusionError.set(`Es lassen sich höchstens ${MAX_EXCLUSIONS} Zutaten ausschließen.`);
      return;
    }
    if (this.exclusions().includes(name)) {
      this.exclusionError.set('Diese Zutat ist schon ausgeschlossen.');
      return;
    }
    this.exclusions.update((exclusions) => [...exclusions, name]);
    this.exclusionDraft.set('');
    this.exclusionError.set(null);
  }

  protected removeExclusion(name: string): void {
    this.exclusions.update((exclusions) => exclusions.filter((entry) => entry !== name));
    this.exclusionError.set(null);
  }

  protected save(): void {
    submit(this.form, async () => {
      const drafts: HouseholdRuleDraft[] = [];
      const exclusions = this.exclusions();
      if (exclusions.length > 0) {
        drafts.push({
          ruleType: 'EXCLUDE_INGREDIENT',
          numericValue: null,
          textValue: null,
          exclusions,
        });
      }
      for (const type of NUMERIC_RULE_TYPES) {
        drafts.push({
          ruleType: type,
          numericValue: this.valueOf(type),
          textValue: null,
          exclusions: [],
        });
      }
      this.saved.emit(drafts);
    });
  }
}
