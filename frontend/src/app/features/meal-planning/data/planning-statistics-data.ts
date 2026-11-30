import { httpResource } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';

import { WorkspaceService } from '../../../core/workspace/workspace-service';
import { PlanningStatistics } from '../model/planning-statistics.model';
import { PlanningStatisticsApi } from './planning-statistics-api';

/**
 * Reaktiver Lesezugriff auf die Auswertung der Planperioden.
 *
 * Route-scoped (siehe `routes.ts`): der Zustand lebt nur, solange das
 * Feature aktiv ist. Der Request folgt dem Workspace — wechselt der Haushalt,
 * lädt die Auswertung neu.
 */
@Injectable()
export class PlanningStatisticsData {
  private readonly statisticsApi = inject(PlanningStatisticsApi);
  private readonly workspace = inject(WorkspaceService);

  readonly householdId = computed(() => this.workspace.currentHouseholdId());

  readonly statistics = httpResource<PlanningStatistics[]>(() => {
    const householdId = this.householdId();
    if (householdId === null) {
      return undefined;
    }
    return this.statisticsApi.listUrl(householdId);
  });

  /**
   * Die abgeschlossenen Perioden — absteigend nach Periode.
   *
   * Im Fehlerfall liefert der Resource-Stand keinen Wert; die Liste bleibt
   * dann leer, statt die aufrufende Seite zu zerreißen.
   */
  readonly periods = computed(() =>
    this.statistics.error() !== null
      ? []
      : [...(this.statistics.value() ?? [])].sort((a, b) => b.periodStart.localeCompare(a.periodStart)),
  );

  private readonly visited = signal(false);

  /** Beim erneuten Betreten der Seite wird neu gelesen. */
  onEnter(): void {
    if (this.visited()) {
      this.reload();
    }
    this.visited.set(true);
  }

  reload(): void {
    if (this.householdId() !== null) {
      this.statistics.reload();
    }
  }
}
