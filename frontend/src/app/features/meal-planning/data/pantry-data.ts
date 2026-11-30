import { httpResource } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { WorkspaceService } from '../../../core/workspace/workspace-service';
import { PantryStock, PantryStockDraft } from '../model/pantry.model';
import { PantryApi } from './pantry-api';

/**
 * Reaktiver Lesezugriff auf den Vorratsbestand des gewählten Haushalts.
 *
 * Route-scoped (siehe `routes.ts`): der Zustand lebt nur, solange das
 * Feature aktiv ist. Der Request folgt dem Workspace — wechselt der Haushalt,
 * lädt der Bestand neu.
 */
@Injectable()
export class PantryData {
  private readonly pantryApi = inject(PantryApi);
  private readonly workspace = inject(WorkspaceService);

  readonly householdId = computed(() => this.workspace.currentHouseholdId());

  readonly stocks = httpResource<PantryStock[]>(() => {
    const householdId = this.householdId();
    if (householdId === null) {
      return undefined;
    }
    return this.pantryApi.listUrl(householdId);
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
      this.stocks.reload();
    }
  }

  /** Nimmt einen Artikel in den Vorrat auf (AC47). */
  async addStock(stock: PantryStockDraft): Promise<void> {
    await firstValueFrom(this.pantryApi.addStock(this.requiredHouseholdId(), stock));
    this.reload();
  }

  /** Korrigiert den Bestand von Hand. */
  async correctStock(stockId: number, amount: number): Promise<void> {
    await firstValueFrom(this.pantryApi.correctStock(this.requiredHouseholdId(), stockId, amount));
    this.reload();
  }

  /** Bucht einen Verbrauch — der Bestand sinkt (AC48). */
  async consume(stockId: number, amount: number): Promise<void> {
    await firstValueFrom(this.pantryApi.consume(this.requiredHouseholdId(), stockId, amount));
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
