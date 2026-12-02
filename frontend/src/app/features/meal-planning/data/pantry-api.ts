import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_CONFIG } from '../../../core/config/api.config';
import { PantryStock, PantryStockDraft } from '../model/pantry.model';

/**
 * Zugriff auf den Vorratsbestand des Haushalts (Daten-Schicht).
 *
 * Lesen läuft über `httpResource` (siehe `PantryData`), Schreiben hier über
 * `HttpClient`.
 */
@Injectable({ providedIn: 'root' })
export class PantryApi {
  private readonly http = inject(HttpClient);

  listUrl(householdId: number): string {
    return `${API_CONFIG.basePath}/households/${householdId}/pantry`;
  }

  /** Nimmt einen Artikel in den Vorrat auf (AC47). */
  addStock(householdId: number, stock: PantryStockDraft): Observable<PantryStock> {
    return this.http.post<PantryStock>(`${this.listUrl(householdId)}/stocks`, {
      name: stock.name,
      amount: stock.amount,
      unit: stock.unit,
    });
  }

  /** Korrigiert den Bestand von Hand. */
  correctStock(householdId: number, stockId: number, amount: number): Observable<PantryStock> {
    return this.http.put<PantryStock>(`${this.listUrl(householdId)}/stocks/${stockId}`, { amount });
  }

  /** Bucht einen Verbrauch — der Bestand sinkt (AC48). */
  consume(householdId: number, stockId: number, amount: number): Observable<void> {
    return this.http.post<void>(`${this.listUrl(householdId)}/stocks/${stockId}/consumptions`, {
      amount,
    });
  }
}
