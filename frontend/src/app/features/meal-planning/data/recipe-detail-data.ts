import { httpResource } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute } from '@angular/router';
import { firstValueFrom } from 'rxjs';

import { WorkspaceService } from '../../../core/workspace/workspace-service';
import { Recipe, RecipeNote } from '../model/recipe.model';
import { RecipeApi } from './recipe-api';

/**
 * Reaktiver Lesezugriff auf ein einzelnes Rezept des gewählten Haushalts.
 *
 * Route-scoped (siehe `routes.ts`): der Zustand lebt nur, solange die
 * Rezeptseite aktiv ist. Die Kennung steht in der Route — der Service liest
 * sie aus den Routenparametern, damit die Seite sie nicht doppelt hält.
 */
@Injectable()
export class RecipeDetailData {
  private readonly recipeApi = inject(RecipeApi);
  private readonly workspace = inject(WorkspaceService);
  private readonly route = inject(ActivatedRoute);

  readonly householdId = computed(() => this.workspace.currentHouseholdId());

  private readonly params = toSignal(this.route.paramMap, {
    initialValue: this.route.snapshot.paramMap,
  });

  /** Die Kennung des gezeigten Rezepts — null, wenn die Route sie nicht nennt. */
  readonly recipeId = computed(() => {
    const raw = this.params().get('recipeId');
    const parsed = raw === null ? Number.NaN : Number(raw);
    return Number.isInteger(parsed) && parsed > 0 ? parsed : null;
  });

  readonly recipe = httpResource<Recipe>(() => {
    const householdId = this.householdId();
    const recipeId = this.recipeId();
    if (householdId === null || recipeId === null) {
      return undefined;
    }
    return this.recipeApi.detailUrl(householdId, recipeId);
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
    if (this.householdId() !== null && this.recipeId() !== null) {
      this.recipe.reload();
    }
  }

  /** Schreibt eine eigene Notiz zum Gericht (AC6). */
  async addNote(text: string): Promise<RecipeNote> {
    const note = await firstValueFrom(
      this.recipeApi.addNote(this.requiredHouseholdId(), this.requiredRecipeId(), text),
    );
    this.reload();
    return note;
  }

  /** Löscht das Rezept samt Notizen (AC51). */
  async remove(): Promise<void> {
    await firstValueFrom(this.recipeApi.remove(this.requiredHouseholdId(), this.requiredRecipeId()));
  }

  private requiredHouseholdId(): number {
    const householdId = this.householdId();
    if (householdId === null) {
      throw new Error('Kein Haushalt gewählt.');
    }
    return householdId;
  }

  private requiredRecipeId(): number {
    const recipeId = this.recipeId();
    if (recipeId === null) {
      throw new Error('Kein Rezept gewählt.');
    }
    return recipeId;
  }
}
