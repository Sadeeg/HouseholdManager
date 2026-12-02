import { ChangeDetectionStrategy, Component, input } from '@angular/core';

import { PlanningStatistics as PlanningStatisticsModel } from '../model/planning-statistics.model';
import { formatCount, formatDate, formatEuro } from '../model/format.model';

/**
 * Dumb Component (UI-Schicht): die Auswertung über abgeschlossene
 * Planperioden (AC50).
 *
 * Je Periode: Budget-Auslastung, Einkaufsvolumen und die Zahl der verworfenen
 * Entwürfe. Alle Zahlen in Monospace mit tabellarischen Ziffern.
 *
 * Das Component kennt kein Backend: die Werte kommen per Input.
 */
@Component({
  selector: 'app-planning-statistics',
  template: `
    @if (periods().length === 0) {
      <p class="mp-empty" role="status">
        Noch keine abgeschlossene Woche. Sobald eine Planperiode endet, stehen hier Budget-Auslastung,
        Einkaufsvolumen und die Zahl der verworfenen Entwürfe.
      </p>
    } @else {
      <table class="mp-table">
        <thead>
          <tr>
            <th scope="col">Planperiode</th>
            <th scope="col" class="mp-num">Planwert</th>
            <th scope="col" class="mp-num">Budget</th>
            <th scope="col" class="mp-num">Budget-Auslastung</th>
            <th scope="col" class="mp-num">Einkaufsvolumen</th>
            <th scope="col" class="mp-num">Verworfene Entwürfe</th>
          </tr>
        </thead>
        <tbody>
          @for (period of periods(); track period.periodStart) {
            <tr>
              <td class="mp-mono">
                {{ formatDate(period.periodStart) }} – {{ formatDate(period.periodEnd) }}
              </td>
              <td class="mp-num">{{ formatEuro(period.planValue) }}</td>
              <td class="mp-num">{{ formatEuro(period.budget) }}</td>
              <td class="mp-num">{{ usage(period) }}</td>
              <td class="mp-num">{{ formatEuro(period.purchaseVolume) }}</td>
              <td class="mp-num">{{ formatCount(period.discardedDrafts) }}</td>
            </tr>
          }
        </tbody>
      </table>
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PlanningStatistics {
  /** Die abgeschlossenen Planperioden. */
  readonly periods = input.required<readonly PlanningStatisticsModel[]>();

  protected readonly formatCount = formatCount;
  protected readonly formatDate = formatDate;
  protected readonly formatEuro = formatEuro;

  /** Die Budget-Auslastung als Prozentangabe. */
  protected usage(period: PlanningStatisticsModel): string {
    if (period.budgetUsage === null) {
      return '—';
    }
    const percent = period.budgetUsage * 100;
    return `${formatCount(Math.round(percent))} %`;
  }
}
