import { httpResource } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { WorkspaceService } from '../../../core/workspace/workspace-service';
import {
  Recipe,
  RecipeImportProposal,
  RecipeSaveData,
  RecipeSummary,
} from '../model/recipe.model';
import { RecipeApi } from './recipe-api';

/**
 * Reaktiver Lesezugriff auf die Rezepte des gewählten Haushalts.
 *
 * Route-scoped (siehe `routes.ts`): der Zustand lebt nur, solange das
 * Feature aktiv ist. Der Request folgt dem Workspace — wechselt der Haushalt,
 * lädt die Liste neu.
 *
 * Suche und Abteilungsfilter stehen in der Liste (`RecipeList`): sie
 * betreffen die Anzeige der bereits geladenen Rezepte, nicht den Serverstand.
 */
@Injectable()
export class RecipeData {
  private readonly recipeApi = inject(RecipeApi);
  private readonly workspace = inject(WorkspaceService);

  readonly householdId = computed(() => this.workspace.currentHouseholdId());

  readonly recipes = httpResource<RecipeSummary[]>(() => {
    const householdId = this.householdId();
    if (householdId === null) {
      return undefined;
    }
    return this.recipeApi.listUrl(householdId);
  });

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
      this.recipes.reload();
    }
  }

  /** Holt den Vorschlag des Modells zur Bestätigung (AC2). */
  async proposeImport(sourceUrl: string): Promise<RecipeImportProposal> {
    return firstValueFrom(this.recipeApi.proposeImport(this.requiredHouseholdId(), sourceUrl));
  }

  /** Speichert das bestätigte Rezept (AC3). */
  async save(data: RecipeSaveData): Promise<Recipe> {
    const recipe = await firstValueFrom(this.recipeApi.save(this.requiredHouseholdId(), data));
    this.reload();
    return recipe;
  }

  /** Löscht ein Rezept samt Notizen (AC51). */
  async remove(recipeId: number): Promise<void> {
    await firstValueFrom(this.recipeApi.remove(this.requiredHouseholdId(), recipeId));
    this.reload();
  }

  private requiredHouseholdId(): number {
    const householdId = this.householdId();
    if (householdId === null) {
      throw new Error('Kein Haushalt gewählt.');
    }
    return householdId;
  }
}
