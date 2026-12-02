import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_CONFIG } from '../../../core/config/api.config';
import { MealPlan, MealPlanDraft } from '../model/meal-plan.model';

/**
 * Zugriff auf die Plan-Ressource des Haushalts (Daten-Schicht).
 *
 * Lesen läuft über `httpResource` (siehe `MealPlanData`), Schreiben hier über
 * `HttpClient`.
 */
@Injectable({ providedIn: 'root' })
export class MealPlanApi {
  private readonly http = inject(HttpClient);

  /** Der aktive Plan — leer, wenn der Haushalt noch keinen Plan hat. */
  activeUrl(householdId: number): string {
    return `${this.baseUrl(householdId)}/active`;
  }

  draftsUrl(householdId: number): string {
    return `${this.baseUrl(householdId)}/drafts`;
  }

  draftUrl(householdId: number, draftId: number): string {
    return `${this.draftsUrl(householdId)}/${draftId}`;
  }

  /** Markiert einen Abend als ausgefallen (AC35). */
  skipEvening(householdId: number, entryId: number): Observable<MealPlan> {
    return this.http.post<MealPlan>(`${this.activeUrl(householdId)}/entries/${entryId}/skip`, {});
  }

  /** Tauscht zwei Abende des aktiven Plans (AC34). */
  swapEvenings(
    householdId: number,
    firstEntryId: number,
    secondEntryId: number,
  ): Observable<MealPlan> {
    return this.http.post<MealPlan>(`${this.activeUrl(householdId)}/swap`, {
      firstEntryId,
      secondEntryId,
    });
  }

  /** Ersetzt das Gericht eines Abends (AC52). */
  replaceEntry(householdId: number, entryId: number, recipeId: number): Observable<MealPlan> {
    return this.http.patch<MealPlan>(`${this.activeUrl(householdId)}/entries/${entryId}`, { recipeId });
  }

  /** Erzeugt einen Entwurf (AC15). */
  createDraft(householdId: number): Observable<MealPlanDraft> {
    return this.http.post<MealPlanDraft>(this.draftsUrl(householdId), {});
  }

  /** Ändert die Portionszahl eines Gerichts im Entwurf (AC19). */
  updateDraftServings(
    householdId: number,
    draftId: number,
    entryId: number,
    servings: number,
  ): Observable<MealPlanDraft> {
    return this.http.patch<MealPlanDraft>(
      `${this.draftUrl(householdId, draftId)}/entries/${entryId}`,
      { servings },
    );
  }

  /** Übernimmt das fehlende Rezept eines Entwurfsabends (AC21). */
  importDraftRecipe(householdId: number, draftId: number, entryId: number): Observable<MealPlanDraft> {
    return this.http.post<MealPlanDraft>(
      `${this.draftUrl(householdId, draftId)}/entries/${entryId}/recipe`,
      {},
    );
  }

  /** Gibt den Entwurf frei (AC32) — gesperrt, solange etwas fehlt. */
  releaseDraft(householdId: number, draftId: number): Observable<void> {
    return this.http.post<void>(`${this.draftUrl(householdId, draftId)}/release`, {});
  }

  /** Verwirft den Entwurf (AC30). */
  discardDraft(householdId: number, draftId: number): Observable<void> {
    return this.http.post<void>(`${this.draftUrl(householdId, draftId)}/discard`, {});
  }

  private baseUrl(householdId: number): string {
    return `${API_CONFIG.basePath}/households/${householdId}/meal-plans`;
  }
}
