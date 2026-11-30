import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_CONFIG } from '../../../core/config/api.config';
import { ShoppingListItem, ShoppingListItemDraft } from '../model/shopping-list.model';

/**
 * Zugriff auf die Einkaufsliste des Haushalts (Daten-Schicht).
 *
 * Lesen läuft über `httpResource` (siehe `ShoppingListData`), Schreiben hier
 * über `HttpClient`.
 */
@Injectable({ providedIn: 'root' })
export class ShoppingListApi {
  private readonly http = inject(HttpClient);

  listUrl(householdId: number): string {
    return `${API_CONFIG.basePath}/households/${householdId}/shopping-list`;
  }

  /** Fügt einen eigenen Artikel hinzu (AC41). */
  addItem(householdId: number, item: ShoppingListItemDraft): Observable<ShoppingListItem> {
    return this.http.post<ShoppingListItem>(`${this.listUrl(householdId)}/items`, {
      name: item.name,
      amount: item.amount,
      unit: item.unit,
      price: item.price,
      category: item.category,
    });
  }

  /** Löscht einen eigenen Artikel — der Vorratsbestand bleibt unverändert (AC53). */
  deleteItem(householdId: number, itemId: number): Observable<void> {
    return this.http.delete<void>(`${this.listUrl(householdId)}/items/${itemId}`);
  }

  /** Haktt einen eigenen Artikel ab (AC43, AC44). */
  checkItem(householdId: number, itemId: number): Observable<void> {
    return this.http.post<void>(`${this.listUrl(householdId)}/items/${itemId}/check`, {});
  }

  /** Haktt einen abgeleiteten Artikel ab (AC43, AC44). */
  checkIngredient(
    householdId: number,
    planEntryId: number,
    ingredientId: number,
  ): Observable<void> {
    return this.http.post<void>(
      `${this.listUrl(householdId)}/entries/${planEntryId}/ingredients/${ingredientId}/check`,
      {},
    );
  }
}
