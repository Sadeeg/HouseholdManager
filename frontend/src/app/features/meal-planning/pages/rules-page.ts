import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';

import { apiErrorMessage } from '../data/api-error';
import { HouseholdRuleData } from '../data/household-rule-data';
import { HouseholdRuleDraft } from '../model/household-rule.model';
import { HouseholdRules } from '../ui/household-rules';

/**
 * Smart Component (Feature-Schicht): der Bereich „Regeln".
 *
 * Zeigt die Hausregeln des Haushalts (AC9) und speichert die geänderten
 * Werte (AC10). Je Regelart ein Feld; eine Regelart ohne Wert wirkt nicht
 * (AC12) — das steht am Feld.
 *
 * Geänderte Regeln gelten erst für neu erzeugte Entwürfe (AC13) — der Hinweis
 * steht über dem Formular.
 */
@Component({
  selector: 'app-rules-page',
  imports: [HouseholdRules],
  template: `
    <div class="mp-stack">
      @if (loading()) {
        <p class="mp-state">Regeln werden geladen …</p>
      } @else if (failed()) {
        <p class="mp-state mp-state--error" role="alert">
          Die Hausregeln konnten nicht geladen werden.
          <button type="button" class="hm-link-action" (click)="reload()">ERNEUT VERSUCHEN</button>
        </p>
      } @else {
        <p class="mp-hint">
          Geänderte Regeln gelten erst für neu erzeugte Entwürfe — bestehende Entwürfe behalten ihr
          Prüfergebnis.
        </p>

        <app-household-rules [rules]="rules()" [saving]="saving()" (saved)="save($event)" />

        @if (error(); as message) {
          <p class="mp-state mp-state--error" role="alert">{{ message }}</p>
        }
      }
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RulesPage implements OnInit {
  private readonly ruleData = inject(HouseholdRuleData);

  protected readonly rules = computed(() => this.ruleData.rules.value() ?? []);
  protected readonly loading = computed(() => this.ruleData.rules.isLoading());
  protected readonly failed = computed(() => this.ruleData.rules.error() !== null);

  /** Läuft das Speichern? */
  protected readonly saving = signal(false);
  /** Der allgemeine Fehlerhinweis der Oberfläche. */
  protected readonly error = signal<string | null>(null);

  protected reload(): void {
    this.ruleData.reload();
  }

  /** Speichert die geänderten Regeln (AC10). */
  protected async save(drafts: readonly HouseholdRuleDraft[]): Promise<void> {
    this.saving.set(true);
    this.error.set(null);
    try {
      await this.ruleData.save(drafts);
    } catch (error) {
      this.error.set(
        apiErrorMessage(error, {
          action: 'Die Hausregeln konnten nicht gespeichert werden.',
          invalid: 'Die Angaben wurden nicht angenommen.',
        }),
      );
    } finally {
      this.saving.set(false);
    }
  }

  /** Beim erneuten Betreten der Seite wird der Stand neu gelesen. */
  ngOnInit(): void {
    this.ruleData.onEnter();
  }
}
