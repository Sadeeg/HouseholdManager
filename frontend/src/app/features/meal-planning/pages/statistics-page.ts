import { ChangeDetectionStrategy, Component, OnInit, computed, inject } from '@angular/core';

import { PlanningStatisticsData } from '../data/planning-statistics-data';
import { PlanningStatistics } from '../ui/planning-statistics';

/**
 * Smart Component (Feature-Schicht): der Bereich „Auswertung".
 *
 * Zeigt je abgeschlossener Planperiode die Budget-Auslastung, das
 * Einkaufsvolumen und die Zahl der verworfenen Entwürfe (AC50).
 */
@Component({
  selector: 'app-statistics-page',
  imports: [PlanningStatistics],
  template: `
    <div class="mp-stack">
      @if (loading()) {
        <p class="mp-state">Auswertung wird geladen …</p>
      } @else if (failed()) {
        <p class="mp-state mp-state--error" role="alert">
          Die Auswertung konnte nicht geladen werden.
          <button type="button" class="hm-link-action" (click)="reload()">ERNEUT VERSUCHEN</button>
        </p>
      } @else {
        <app-planning-statistics [periods]="periods()" />
      }
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class StatisticsPage implements OnInit {
  private readonly statisticsData = inject(PlanningStatisticsData);

  protected readonly periods = computed(() => this.statisticsData.periods());
  protected readonly loading = computed(() => this.statisticsData.statistics.isLoading());
  protected readonly failed = computed(() => this.statisticsData.statistics.error() !== null);

  protected reload(): void {
    this.statisticsData.reload();
  }

  /** Beim erneuten Betreten der Seite wird der Stand neu gelesen. */
  ngOnInit(): void {
    this.statisticsData.onEnter();
  }
}
