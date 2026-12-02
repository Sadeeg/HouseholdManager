import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';

import { MealPlanDraft } from '../model/meal-plan.model';
import { formatCount, formatDate, formatEuro } from '../model/format.model';

/**
 * Dumb Component (UI-Schicht): die Liste der offenen Entwürfe.
 *
 * Je Entwurf stehen die Planperiode und die Werte. Der Entwurf wird gewählt
 * und in der Detailansicht geprüft — dort stehen die Abende, die Verstöße und
 * die Aktionen.
 *
 * Das Component kennt kein Backend: die Entwürfe kommen per Input, die
 * Auswahl geht per Output heraus.
 */
@Component({
  selector: 'app-meal-plan-drafts',
  template: `
    @if (drafts().length === 0) {
      <p class="mp-empty" role="status">
        Kein Entwurf. Erzeuge einen Entwurf, um die nächsten sieben Abende zu planen.
      </p>
    } @else {
      <ul class="mp-list">
        @for (draft of drafts(); track draft.id) {
          <li class="mp-list__item">
            <div>
              <p class="mp-list__title">
                {{ formatDate(draft.periodStart) }} – {{ formatDate(draft.periodEnd) }}
              </p>
              <p class="mp-list__meta">
                Planwert {{ formatEuro(draft.planValue) }} · Nettowert {{ formatEuro(draft.netValue) }} ·
                {{ formatCount(draft.meatDays) }} Fleisch · {{ formatCount(draft.fishDays) }} Fisch ·
                {{ formatCount(draft.vegetarianDays) }} vegetarisch
              </p>
            </div>
            <button
              type="button"
              class="hm-button hm-button--secondary"
              [attr.aria-pressed]="draft.id === selectedId()"
              (click)="draftSelected.emit(draft.id)"
            >
              {{ draft.id === selectedId() ? 'Geprüft' : 'Prüfen' }}
            </button>
          </li>
        }
      </ul>
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MealPlanDrafts {
  /** Die offenen Entwürfe des Haushalts. */
  readonly drafts = input.required<readonly MealPlanDraft[]>();
  /** Der gerade geprüfte Entwurf. */
  readonly selectedId = input<number | null>(null);

  readonly draftSelected = output<number>();

  protected readonly formatCount = formatCount;
  protected readonly formatDate = formatDate;
  protected readonly formatEuro = formatEuro;
}
