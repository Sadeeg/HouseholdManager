import { httpResource } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { WorkspaceService } from '../../../core/workspace/workspace-service';
import { MealPlanDraft } from '../model/meal-plan.model';
import { MealPlanApi } from './meal-plan-api';

/**
 * Reaktiver Lesezugriff auf die Entwürfe des gewählten Haushalts.
 *
 * Route-scoped (siehe `routes.ts`): der Zustand lebt nur, solange der
 * Bereich „Entwürfe" aktiv ist. Der Request folgt dem Workspace — wechselt
 * der Haushalt, laden die Entwürfe neu.
 *
 * Die Liste liefert jeden Entwurf mit seinen Abenden und Verstößen — die
 * Detailansicht braucht keinen zweiten Request.
 */
@Injectable()
export class MealPlanDraftData {
  private readonly mealPlanApi = inject(MealPlanApi);
  private readonly workspace = inject(WorkspaceService);

  readonly householdId = computed(() => this.workspace.currentHouseholdId());

  readonly drafts = httpResource<MealPlanDraft[]>(() => {
    const householdId = this.householdId();
    if (householdId === null) {
      return undefined;
    }
    return this.mealPlanApi.draftsUrl(householdId);
  });

  /**
   * Die offenen Entwürfe — absteigend nach Periode, der neueste zuerst.
   *
   * Im Fehlerfall liefert der Resource-Stand keinen Wert; die Liste bleibt
   * dann leer, statt die aufrufende Seite zu zerreißen.
   */
  readonly openDrafts = computed(() =>
    this.drafts.error() !== null
      ? []
      : [...(this.drafts.value() ?? [])].sort((a, b) => b.periodStart.localeCompare(a.periodStart)),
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
      this.drafts.reload();
    }
  }

  /** Erzeugt einen Entwurf (AC15). */
  async create(): Promise<MealPlanDraft> {
    const draft = await firstValueFrom(this.mealPlanApi.createDraft(this.requiredHouseholdId()));
    this.reload();
    return draft;
  }

  /** Gibt den Entwurf frei (AC32) — gesperrt, solange etwas fehlt. */
  async release(draftId: number): Promise<void> {
    await firstValueFrom(this.mealPlanApi.releaseDraft(this.requiredHouseholdId(), draftId));
    this.reload();
  }

  /** Verwirft den Entwurf (AC30). */
  async discard(draftId: number): Promise<void> {
    await firstValueFrom(this.mealPlanApi.discardDraft(this.requiredHouseholdId(), draftId));
    this.reload();
  }

  /** Ändert die Portionszahl eines Gerichts im Entwurf (AC19). */
  async updateServings(draftId: number, entryId: number, servings: number): Promise<void> {
    await firstValueFrom(
      this.mealPlanApi.updateDraftServings(this.requiredHouseholdId(), draftId, entryId, servings),
    );
    this.reload();
  }

  /** Übernimmt das fehlende Rezept eines Entwurfsabends (AC21). */
  async importRecipe(draftId: number, entryId: number): Promise<void> {
    await firstValueFrom(
      this.mealPlanApi.importDraftRecipe(this.requiredHouseholdId(), draftId, entryId),
    );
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
