import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';

import { apiErrorMessage } from '../data/api-error';
import { PantryData } from '../data/pantry-data';
import { PantryStock, PantryStockDraft } from '../model/pantry.model';
import { Pantry } from '../ui/pantry';

/**
 * Smart Component (Feature-Schicht): der Bereich „Vorrat".
 *
 * Zeigt den Bestand (AC47), nimmt Artikel auf und bucht Verbrauch (AC48).
 * Eine Verbrauchsbuchung über den Bestand lehnt das Backend ab — die
 * Oberfläche nennt dabei den Artikel, um den es geht (UX-Tabelle „Vorrat").
 */
@Component({
  selector: 'app-pantry-page',
  imports: [Pantry],
  template: `
    <div class="mp-stack">
      @if (loading()) {
        <p class="mp-state">Vorrat wird geladen …</p>
      } @else if (failed()) {
        <p class="mp-state mp-state--error" role="alert">
          Der Vorratsbestand konnte nicht geladen werden.
          <button type="button" class="hm-link-action" (click)="reload()">ERNEUT VERSUCHEN</button>
        </p>
      } @else {
        <app-pantry
          [stocks]="stocks()"
          [busy]="busy()"
          (added)="add($event)"
          (consumeRequested)="consume($event)"
          (correctRequested)="correct($event)"
        />
      }

      @if (error(); as message) {
        <p class="mp-state mp-state--error" role="alert">{{ message }}</p>
      }
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PantryPage implements OnInit {
  private readonly pantryData = inject(PantryData);

  protected readonly stocks = computed(() => this.pantryData.stocks.value() ?? []);
  protected readonly loading = computed(() => this.pantryData.stocks.isLoading());
  protected readonly failed = computed(() => this.pantryData.stocks.error() !== null);

  /** Läuft eine Aktion? */
  protected readonly busy = signal(false);
  /** Der allgemeine Fehlerhinweis der Oberfläche. */
  protected readonly error = signal<string | null>(null);

  protected reload(): void {
    this.pantryData.reload();
  }

  /** Nimmt einen Artikel in den Vorrat auf (AC47). */
  protected async add(draft: PantryStockDraft): Promise<void> {
    await this.run(
      () => this.pantryData.addStock(draft),
      'Der Artikel konnte nicht aufgenommen werden.',
      'Der Artikel wurde nicht angenommen — eine Bezeichnung ist nötig.',
    );
  }

  /** Bucht einen Verbrauch (AC48). */
  protected async consume(change: { stock: PantryStock; amount: number }): Promise<void> {
    await this.run(
      () => this.pantryData.consume(change.stock.id, change.amount),
      `Der Verbrauch von „${change.stock.name}" konnte nicht gebucht werden.`,
      `Der Verbrauch von „${change.stock.name}" ist größer als der Bestand.`,
    );
  }

  /**
   * Korrigiert den Bestand von Hand (Scope: „Bestand verändert sich nur über
   * Abhaken, Verbrauchsbuchung und Korrektur").
   */
  protected async correct(change: { stock: PantryStock; amount: number }): Promise<void> {
    await this.run(
      () => this.pantryData.correctStock(change.stock.id, change.amount),
      `Der Bestand von „${change.stock.name}" konnte nicht korrigiert werden.`,
      `Der Bestand von „${change.stock.name}" wurde nicht angenommen — die Menge darf nicht negativ sein.`,
    );
  }

  /** Führt eine Aktion aus und meldet einen Fehler allgemein. */
  private async run(
    action: () => Promise<void>,
    failure: string,
    invalid?: string,
  ): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      await action();
    } catch (error) {
      this.error.set(
        apiErrorMessage(error, {
          action: failure,
          invalid,
        }),
      );
    } finally {
      this.busy.set(false);
    }
  }

  /** Beim erneuten Betreten der Seite wird der Stand neu gelesen. */
  ngOnInit(): void {
    this.pantryData.onEnter();
  }
}
