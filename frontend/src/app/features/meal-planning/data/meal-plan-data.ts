import { httpResource } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { WorkspaceService } from '../../../core/workspace/workspace-service';
import { MealPlan } from '../model/meal-plan.model';
import { MealPlanApi } from './meal-plan-api';

/**
 * Reaktiver Lesezugriff auf den aktiven Plan des gewählten Haushalts.
 *
 * Route-scoped (siehe `routes.ts`): der Zustand lebt nur, solange das
 * Feature aktiv ist. Der Request folgt dem Workspace — wechselt der Haushalt,
 * lädt der Plan neu.
 *
 * Das Backend antwortet ohne aktiven Plan mit **leerem Body** (200). Der
 * Plan ist dann `null` — der Leerzustand „kein aktiver Plan" ist damit vom
 * Fehlerzustand zu unterscheiden.
 */
@Injectable()
export class MealPlanData {
  private readonly mealPlanApi = inject(MealPlanApi);
  private readonly workspace = inject(WorkspaceService);

  readonly householdId = computed(() => this.workspace.currentHouseholdId());

  readonly plan = httpResource<MealPlan | null>(() => {
    const householdId = this.householdId();
    if (householdId === null) {
      return undefined;
    }
    return this.mealPlanApi.activeUrl(householdId);
  });

  /** Gibt es einen aktiven Plan? */
  readonly hasPlan = computed(() =>
    this.plan.error() !== null ? false : (this.plan.value() ?? null) !== null,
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
      this.plan.reload();
    }
  }

  /** Markiert einen Abend als ausgefallen (AC35). */
  async skipEvening(entryId: number): Promise<void> {
    await firstValueFrom(this.mealPlanApi.skipEvening(this.requiredHouseholdId(), entryId));
    this.reload();
  }

  /** Tauscht zwei Abende des aktiven Plans (AC34). */
  async swapEvenings(firstEntryId: number, secondEntryId: number): Promise<void> {
    await firstValueFrom(
      this.mealPlanApi.swapEvenings(this.requiredHouseholdId(), firstEntryId, secondEntryId),
    );
    this.reload();
  }

  /** Ersetzt das Gericht eines Abends (AC52). */
  async replaceEntry(entryId: number, recipeId: number): Promise<void> {
    await firstValueFrom(this.mealPlanApi.replaceEntry(this.requiredHouseholdId(), entryId, recipeId));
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
