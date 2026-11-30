import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';

import { API_CONFIG } from '../../../core/config/api.config';

/**
 * Zugriff auf die Auswertung der Planperioden (Daten-Schicht).
 *
 * Nur Lesen — die Auswertung wird aus den abgeschlossenen Perioden berechnet
 * und hat keine Schreibzugriffe.
 */
@Injectable({ providedIn: 'root' })
export class PlanningStatisticsApi {
  private readonly http = inject(HttpClient);

  listUrl(householdId: number): string {
    return `${API_CONFIG.basePath}/households/${householdId}/planning-statistics`;
  }
}
