import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_CONFIG } from '../../../core/config/api.config';
import { Recipe, RecipeImportProposal, RecipeNote, RecipeSaveData } from '../model/recipe.model';

/**
 * Zugriff auf die Rezept-Ressource des Haushalts (Daten-Schicht).
 *
 * Lesen läuft über `httpResource` (siehe `RecipeData`), Schreiben hier über
 * `HttpClient`. Die Basis ist `/api/households/{householdId}/recipes` — das
 * Feature kennt keinen anderen Haushaltskontext.
 */
@Injectable({ providedIn: 'root' })
export class RecipeApi {
  private readonly http = inject(HttpClient);

  listUrl(householdId: number): string {
    return `${this.baseUrl(householdId)}`;
  }

  detailUrl(householdId: number, recipeId: number): string {
    return `${this.baseUrl(householdId)}/${recipeId}`;
  }

  notesUrl(householdId: number, recipeId: number): string {
    return `${this.baseUrl(householdId)}/${recipeId}/notes`;
  }

  /** Holt den Vorschlag des Modells zur Bestätigung (AC2). */
  proposeImport(householdId: number, sourceUrl: string): Observable<RecipeImportProposal> {
    return this.http.post<RecipeImportProposal>(`${this.baseUrl(householdId)}/import`, { sourceUrl });
  }

  /** Speichert das bestätigte Rezept (AC3). */
  save(householdId: number, data: RecipeSaveData): Observable<Recipe> {
    return this.http.post<Recipe>(this.baseUrl(householdId), {
      sourceUrl: data.sourceUrl,
      title: data.title,
      baseServings: data.baseServings,
      activeMinutes: data.activeMinutes,
      totalMinutes: data.totalMinutes,
      sourceHint: data.sourceHint,
      ingredients: data.ingredients.map((ingredient) => ({
        name: ingredient.name,
        amount: ingredient.amount,
        unit: ingredient.unit,
        note: ingredient.note,
        price: ingredient.price,
        category: ingredient.category,
      })),
      notes: data.notes,
    });
  }

  /** Löscht ein Rezept samt Notizen (AC51). */
  remove(householdId: number, recipeId: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl(householdId)}/${recipeId}`);
  }

  /** Schreibt eine eigene Notiz zum Gericht. */
  addNote(householdId: number, recipeId: number, text: string): Observable<RecipeNote> {
    return this.http.post<RecipeNote>(this.notesUrl(householdId, recipeId), { text });
  }

  private baseUrl(householdId: number): string {
    return `${API_CONFIG.basePath}/households/${householdId}/recipes`;
  }
}
