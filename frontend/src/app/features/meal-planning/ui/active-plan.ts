import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';

import { MealPlan, MealPlanEntry } from '../model/meal-plan.model';
import { RecipeSummary } from '../model/recipe.model';
import { formatCount, formatDate, formatEuro } from '../model/format.model';

/**
 * Dumb Component (UI-Schicht): der aktive Plan mit seinen sieben Abenden.
 *
 * Je Abend sichtbar: „Abend ausgefallen markieren" (AC35), „Mit … tauschen"
 * (AC34) und „Gericht ersetzen" (AC52). Der Planwert und der Termin des
 * nächsten Entwurfs stehen über der Liste.
 *
 * Das Component kennt kein Backend: der Plan kommt per Input, die verfügbaren
 * Rezepte für den Ersatz ebenso, die Aktionen gehen per Output heraus.
 */
@Component({
  selector: 'app-active-plan',
  template: `
    <div class="mp-stack">
      <div class="mp-row">
        <span class="mp-list__meta">Planwert {{ formatEuro(plan().planValue) }}</span>
        <span class="mp-list__meta">
          Planperiode {{ formatDate(plan().periodStart) }} – {{ formatDate(plan().periodEnd) }}
        </span>
        @if (plan().nextDraftDate; as nextDraftDate) {
          <span class="mp-list__meta">Nächster Entwurf am {{ formatDate(nextDraftDate) }}</span>
        }
      </div>

      <table class="mp-table">
        <thead>
          <tr>
            <th scope="col">Abend</th>
            <th scope="col">Gericht</th>
            <th scope="col" class="mp-num">Portionen</th>
            <th scope="col" class="mp-num">Aktiv</th>
            <th scope="col">Aktionen</th>
          </tr>
        </thead>
        <tbody>
          @for (entry of plan().entries; track entry.id) {
            <tr>
              <td class="mp-mono">{{ formatDate(entry.planDate) }}</td>
              <td>
                @if (entry.skipped) {
                  <span class="hm-badge hm-badge--neutral">ausgefallen</span>
                }
                {{ entry.title }}
              </td>
              <td class="mp-num">{{ formatCount(entry.servings) }}</td>
              <td class="mp-num">{{ formatCount(entry.activeMinutes) }} min</td>
              <td>
                <div class="mp-stack">
                  <div class="mp-actions">
                    <button
                      type="button"
                      class="hm-button hm-button--secondary"
                      [disabled]="busy() || entry.skipped"
                      (click)="skipRequested.emit(entry.id)"
                    >
                      Abend ausgefallen markieren
                    </button>
                  </div>

                  <div class="mp-row">
                    <div class="mp-field">
                      <label [attr.for]="'swap-' + entry.id">Mit … tauschen</label>
                      <select
                        [id]="'swap-' + entry.id"
                        class="hm-input"
                        [value]="''"
                        [disabled]="busy() || entry.skipped"
                        (change)="onSwap(entry, $event)"
                      >
                        <option value="">Abend wählen</option>
                        @for (other of othersThan(entry); track other.id) {
                          <option [value]="other.id">
                            {{ formatDate(other.planDate) }} — {{ other.title }}
                          </option>
                        }
                      </select>
                    </div>
                    <div class="mp-field">
                      <label [attr.for]="'replace-' + entry.id">Gericht ersetzen</label>
                      <select
                        [id]="'replace-' + entry.id"
                        class="hm-input"
                        [value]="''"
                        [disabled]="busy() || entry.skipped"
                        (change)="onReplace(entry, $event)"
                      >
                        <option value="">Rezept wählen</option>
                        @for (recipe of recipes(); track recipe.id) {
                          <option [value]="recipe.id">{{ recipe.title }}</option>
                        }
                      </select>
                    </div>
                  </div>
                </div>
              </td>
            </tr>
          }
        </tbody>
      </table>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ActivePlan {
  /** Der aktive Plan. */
  readonly plan = input.required<MealPlan>();
  /** Die Rezepte des Haushalts — als Ersatz für einen Abend (AC52). */
  readonly recipes = input<readonly RecipeSummary[]>([]);
  /** True, solange eine Aktion läuft. */
  readonly busy = input<boolean>(false);

  /** Der Abend soll als ausgefallen markiert werden (AC35). */
  readonly skipRequested = output<number>();
  /** Zwei Abende sollen getauscht werden (AC34). */
  readonly swapRequested = output<{ firstEntryId: number; secondEntryId: number }>();
  /** Das Gericht des Abends soll ersetzt werden (AC52). */
  readonly replaceRequested = output<{ entryId: number; recipeId: number }>();

  protected readonly formatCount = formatCount;
  protected readonly formatDate = formatDate;
  protected readonly formatEuro = formatEuro;

  /** Die anderen Abende — Tauschpartner (AC34). */
  protected othersThan(entry: MealPlanEntry): MealPlanEntry[] {
    return this.plan().entries.filter((other) => other.id !== entry.id);
  }

  protected onSwap(entry: MealPlanEntry, event: Event): void {
    const raw = (event.target as HTMLSelectElement).value;
    const secondEntryId = Number(raw);
    if (raw === '' || !Number.isInteger(secondEntryId)) {
      return;
    }
    (event.target as HTMLSelectElement).value = '';
    this.swapRequested.emit({ firstEntryId: entry.id, secondEntryId });
  }

  protected onReplace(entry: MealPlanEntry, event: Event): void {
    const raw = (event.target as HTMLSelectElement).value;
    const recipeId = Number(raw);
    if (raw === '' || !Number.isInteger(recipeId)) {
      return;
    }
    (event.target as HTMLSelectElement).value = '';
    this.replaceRequested.emit({ entryId: entry.id, recipeId });
  }
}
