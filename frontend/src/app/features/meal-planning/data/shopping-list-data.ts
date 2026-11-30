import { httpResource } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { WorkspaceService } from '../../../core/workspace/workspace-service';
import { ShoppingList, ShoppingListItemDraft } from '../model/shopping-list.model';
import { ShoppingListApi } from './shopping-list-api';

/**
 * Reaktiver Lesezugriff auf die Einkaufsliste des gewählten Haushalts.
 *
 * Route-scoped (siehe `routes.ts`): der Zustand lebt nur, solange das
 * Feature aktiv ist. Der Request folgt dem Workspace — wechselt der Haushalt,
 * lädt die Liste neu.
 */
@Injectable()
export class ShoppingListData {
  private readonly shoppingListApi = inject(ShoppingListApi);
  private readonly workspace = inject(WorkspaceService);

  readonly householdId = computed(() => this.workspace.currentHouseholdId());

  readonly list = httpResource<ShoppingList>(() => {
    const householdId = this.householdId();
    if (householdId === null) {
      return undefined;
    }
    return this.shoppingListApi.listUrl(householdId);
  });

  /**
   * Die Artikel — auch die bereits besorgten bleiben sichtbar (AC54).
   *
   * Im Fehlerfall liefert der Resource-Stand keinen Wert; die Liste bleibt
   * dann leer, statt die aufrufende Seite zu zerreißen.
   */
  readonly items = computed(() =>
    this.list.error() !== null ? [] : (this.list.value()?.items ?? []),
  );

  /** Die Summen je Abteilung — vom Server berechnet (AC39). */
  readonly categorySums = computed(() =>
    this.list.error() !== null ? [] : (this.list.value()?.categorySums ?? []),
  );

  /** Die Summe der ganzen Liste — vom Server berechnet (AC39). */
  readonly total = computed(() =>
    this.list.error() !== null ? null : (this.list.value()?.total ?? null),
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
      this.list.reload();
    }
  }

  /** Fügt einen eigenen Artikel hinzu (AC41). */
  async addItem(item: ShoppingListItemDraft): Promise<void> {
    await firstValueFrom(this.shoppingListApi.addItem(this.requiredHouseholdId(), item));
    this.reload();
  }

  /** Löscht einen eigenen Artikel — der Vorratsbestand bleibt unverändert (AC53). */
  async removeItem(itemId: number): Promise<void> {
    await firstValueFrom(this.shoppingListApi.deleteItem(this.requiredHouseholdId(), itemId));
    this.reload();
  }

  /** Haktt einen eigenen Artikel ab (AC43, AC44). */
  async checkItem(itemId: number): Promise<void> {
    await firstValueFrom(this.shoppingListApi.checkItem(this.requiredHouseholdId(), itemId));
    this.reload();
  }

  /** Haktt einen abgeleiteten Artikel ab (AC43, AC44). */
  async checkIngredient(planEntryId: number, ingredientId: number): Promise<void> {
    await firstValueFrom(
      this.shoppingListApi.checkIngredient(this.requiredHouseholdId(), planEntryId, ingredientId),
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
