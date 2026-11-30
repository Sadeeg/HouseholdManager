import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_CONFIG } from '../../../core/config/api.config';
import { HouseholdRule, HouseholdRuleDraft } from '../model/household-rule.model';

/**
 * Zugriff auf die Hausregeln des Haushalts (Daten-Schicht).
 *
 * Lesen läuft über `httpResource` (siehe `HouseholdRuleData`), Schreiben hier
 * über `HttpClient`. Das Backend ersetzt die Regeln des Haushalts beim
 * Speichern (die Anfrage ist eine Liste) — eine Regelart ohne Wert wird
 * dabei nicht gespeichert und verschwindet (AC12).
 */
@Injectable({ providedIn: 'root' })
export class HouseholdRuleApi {
  private readonly http = inject(HttpClient);

  listUrl(householdId: number): string {
    return `${API_CONFIG.basePath}/households/${householdId}/household-rules`;
  }

  /** Ersetzt die Regeln des Haushalts (AC10). */
  update(householdId: number, rules: readonly HouseholdRuleDraft[]): Observable<HouseholdRule[]> {
    return this.http.put<HouseholdRule[]>(this.listUrl(householdId), rules);
  }
}
