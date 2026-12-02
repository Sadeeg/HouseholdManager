import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';

import {
  MealPlanDraft as MealPlanDraftModel,
  MealPlanDraftEntry,
  draftReleaseBlocker,
} from '../model/meal-plan.model';
import { formatCount, formatDate, formatEuro } from '../model/format.model';

/**
 * Dumb Component (UI-Schicht): die Detailansicht eines Entwurfs.
 *
 * Sieben Abendzeilen mit Gericht, Portionen und aktiver Zeit, dazu die
 * Verstoßliste und die fehlenden Rezepte. Die Portionszahl lässt sich je
 * Gericht ändern (AC19); ein fehlendes Rezept kann aus dem Entwurf heraus
 * übernommen werden (AC21).
 *
 * „Freigeben" ist gesperrt, solange ein Rezept fehlt (AC22) oder ein Verstoß
 * offen ist (AC25). Der Knopf bleibt sichtbar, der Grund steht bei ihm.
 *
 * Das Component kennt kein Backend: der Entwurf kommt per Input, die Aktionen
 * gehen per Output heraus.
 */
@Component({
  selector: 'app-meal-plan-draft',
  template: `
    <section class="mp-card">
      <div class="mp-stack">
        <div>
          <p class="mp-label">Planperiode</p>
          <p>{{ formatDate(draft().periodStart) }} – {{ formatDate(draft().periodEnd) }}</p>
          <p class="mp-list__meta">
            Planwert {{ formatEuro(draft().planValue) }} · Nettowert {{ formatEuro(draft().netValue) }} ·
            {{ formatCount(draft().meatDays) }} Fleisch · {{ formatCount(draft().fishDays) }} Fisch ·
            {{ formatCount(draft().vegetarianDays) }} vegetarisch
          </p>
        </div>

        <div>
          <p class="mp-label">Abende</p>
          <table class="mp-table">
            <thead>
              <tr>
                <th scope="col">Abend</th>
                <th scope="col">Gericht</th>
                <th scope="col">Portionen</th>
                <th scope="col" class="mp-num">Aktiv</th>
              </tr>
            </thead>
            <tbody>
              @for (entry of draft().entries; track entry.id) {
                <tr>
                  <td class="mp-mono">{{ formatDate(entry.planDate) }}</td>
                  <td>
                    {{ entry.title }}
                    @if (entry.recipeMissing) {
                      <span class="hm-badge hm-badge--warning">Rezept fehlt</span>
                    }
                  </td>
                  <td>
                    <label class="mp-visually-hidden" [attr.for]="'servings-' + entry.id">
                      Portionen für {{ entry.title }}
                    </label>
                    <input
                      [id]="'servings-' + entry.id"
                      class="hm-input mp-input--number"
                      type="number"
                      min="1"
                      [value]="entry.servings"
                      (change)="onServings(entry, $event)"
                    />
                  </td>
                  <td class="mp-num">{{ formatCount(entry.activeMinutes) }} min</td>
                </tr>
              }
            </tbody>
          </table>
        </div>

        @if (missingRecipes().length > 0) {
          <div>
            <p class="mp-label">Fehlende Rezepte</p>
            <ul class="mp-list">
              @for (entry of missingRecipes(); track entry.id) {
                <li class="mp-list__item">
                  <span>{{ entry.title }}</span>
                  <button
                    type="button"
                    class="hm-button hm-button--secondary"
                    [disabled]="busy()"
                    (click)="importRecipeRequested.emit(entry.id)"
                  >
                    Rezept übernehmen
                  </button>
                </li>
              }
            </ul>
          </div>
        }

        <div>
          <p class="mp-label">Verstöße</p>
          @if (draft().violations.length === 0) {
            <p class="mp-empty">Der Entwurf verstößt gegen keine Hausregel.</p>
          } @else {
            <ul class="mp-list">
              @for (violation of draft().violations; track violation.id ?? violation.message) {
                <li class="mp-list__item">
                  <span>{{ violation.message }}</span>
                </li>
              }
            </ul>
          }
        </div>

        <div class="mp-actions">
          <button
            type="button"
            class="hm-button hm-button--primary"
            [disabled]="blocker() !== null || busy()"
            [attr.title]="blocker() ?? null"
            (click)="releaseRequested.emit(draft().id)"
          >
            Freigeben
          </button>
          @if (blocker(); as reason) {
            <span class="mp-hint">{{ reason }}</span>
          }
          <button
            type="button"
            class="hm-button hm-button--danger"
            [disabled]="busy()"
            (click)="discardRequested.emit(draft().id)"
          >
            Verwerfen
          </button>
        </div>
      </div>
    </section>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MealPlanDraft {
  /** Der geprüfte Entwurf. */
  readonly draft = input.required<MealPlanDraftModel>();
  /** True, solange eine Aktion läuft. */
  readonly busy = input<boolean>(false);

  /** Der Entwurf soll freigegeben werden (AC32). */
  readonly releaseRequested = output<number>();
  /** Der Entwurf soll verworfen werden (AC30). */
  readonly discardRequested = output<number>();
  /** Die Portionszahl eines Gerichts wurde geändert (AC19). */
  readonly servingsChanged = output<{ entryId: number; servings: number }>();
  /** Ein fehlendes Rezept soll aus dem Entwurf übernommen werden (AC21). */
  readonly importRecipeRequested = output<number>();

  protected readonly formatCount = formatCount;
  protected readonly formatDate = formatDate;
  protected readonly formatEuro = formatEuro;

  /** Der Grund, warum der Entwurf noch nicht freigegeben werden kann. */
  protected blocker(): string | null {
    return draftReleaseBlocker(this.draft());
  }

  /** Die Abende, für die noch kein Rezept gespeichert ist (AC20). */
  protected missingRecipes(): MealPlanDraftEntry[] {
    return this.draft().entries.filter((entry) => entry.recipeMissing);
  }

  protected onServings(entry: MealPlanDraftEntry, event: Event): void {
    const raw = (event.target as HTMLInputElement).value.trim();
    if (raw === '') {
      return;
    }
    const servings = Number(raw);
    if (!Number.isInteger(servings) || servings < 1) {
      return;
    }
    this.servingsChanged.emit({ entryId: entry.id, servings });
  }
}
