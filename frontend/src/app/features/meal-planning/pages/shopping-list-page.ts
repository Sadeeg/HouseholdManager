import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';

import { ConfirmDialog } from '../../../shared/components/confirm-dialog/confirm-dialog';
import { apiErrorMessage } from '../data/api-error';
import { ShoppingListData } from '../data/shopping-list-data';
import { ShoppingListItem, ShoppingListItemDraft } from '../model/shopping-list.model';
import { ShoppingList } from '../ui/shopping-list';
import { ShoppingListItemForm } from '../ui/shopping-list-item-form';

/**
 * Smart Component (Feature-Schicht): der Bereich „Einkaufsliste".
 *
 * Zeigt die Artikel nach Abteilungen mit Menge, Preis und Summen (AC37–AC39).
 * Eigene Artikel lassen sich ergänzen (AC41) und entfernen (AC53) — das
 * Entfernen fragt nach und nennt, dass der Vorratsbestand unverändert bleibt.
 *
 * Ein abgehakter Artikel bleibt sichtbar und trägt den Vermerk „besorgt"
 * (AC54) — er verschwindet erst, wenn der aktive Plan wechselt.
 */
@Component({
  selector: 'app-shopping-list-page',
  imports: [ShoppingList, ShoppingListItemForm, ConfirmDialog],
  template: `
    <div class="mp-stack">
      @if (loading()) {
        <p class="mp-state">Einkaufsliste wird geladen …</p>
      } @else if (failed()) {
        <p class="mp-state mp-state--error" role="alert">
          Die Einkaufsliste konnte nicht geladen werden.
          <button type="button" class="hm-link-action" (click)="reload()">ERNEUT VERSUCHEN</button>
        </p>
      } @else {
        <app-shopping-list
          [items]="items()"
          [categorySums]="categorySums()"
          [total]="total()"
          [busy]="busy()"
          (checkRequested)="check($event)"
          (removeRequested)="askRemove($event)"
        />

        <section class="mp-card" aria-labelledby="own-item-title">
          <h3 id="own-item-title" class="mp-section-title">Eigener Artikel</h3>
          <app-shopping-list-item-form [busy]="busy()" (added)="add($event)" />
        </section>
      }

      @if (error(); as message) {
        <p class="mp-state mp-state--error" role="alert">{{ message }}</p>
      }
    </div>

    @if (removal(); as item) {
      <app-confirm-dialog
        title="Artikel entfernen"
        description="Der Artikel wird von der Einkaufsliste entfernt."
        [detail]="removalDetail(item)"
        actionLabel="Artikel entfernen"
        busyLabel="Wird entfernt …"
        [busy]="busy()"
        (confirmed)="remove(item)"
        (cancelled)="removal.set(null)"
      />
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ShoppingListPage implements OnInit {
  private readonly listData = inject(ShoppingListData);

  protected readonly items = computed(() => this.listData.items());
  protected readonly categorySums = computed(() => this.listData.categorySums());
  protected readonly total = computed(() => this.listData.total());
  protected readonly loading = computed(() => this.listData.list.isLoading());
  protected readonly failed = computed(() => this.listData.list.error() !== null);

  /** Läuft eine Aktion? */
  protected readonly busy = signal(false);
  /** Der allgemeine Fehlerhinweis der Oberfläche. */
  protected readonly error = signal<string | null>(null);
  /** Der eigene Artikel, dessen Entfernen bestätigt werden soll. */
  protected readonly removal = signal<ShoppingListItem | null>(null);

  protected reload(): void {
    this.listData.reload();
  }

  /** Fügt einen eigenen Artikel hinzu (AC41). */
  protected async add(draft: ShoppingListItemDraft): Promise<void> {
    await this.run(
      () => this.listData.addItem(draft),
      'Der Artikel konnte nicht hinzugefügt werden.',
      'Der Artikel wurde nicht angenommen — eine Bezeichnung ist nötig.',
    );
  }

  /** Haktt einen Artikel ab (AC43, AC44). */
  protected async check(item: ShoppingListItem): Promise<void> {
    if (item.own && item.id !== null) {
      await this.run(
        () => this.listData.checkItem(item.id as number),
        'Der Artikel konnte nicht abgehakt werden.',
      );
      return;
    }
    if (item.planEntryId !== null && item.ingredientId !== null) {
      await this.run(
        () => this.listData.checkIngredient(item.planEntryId as number, item.ingredientId as number),
        'Der Artikel konnte nicht abgehakt werden.',
      );
      return;
    }
    this.error.set('Der Artikel lässt sich nicht abhaken — er gehört zu keinem Planabend.');
  }

  protected askRemove(item: ShoppingListItem): void {
    this.removal.set(item);
  }

  /** Die Beschreibung des Entfernens — nennt den Artikel und den Vorrat. */
  protected removalDetail(item: ShoppingListItem): string {
    return `„${item.name}" wird von der Einkaufsliste entfernt. Der Vorratsbestand bleibt unverändert.`;
  }

  /** Entfernt einen eigenen Artikel (AC53). */
  protected async remove(item: ShoppingListItem): Promise<void> {
    if (item.id === null) {
      this.removal.set(null);
      this.error.set('Der Artikel lässt sich nicht entfernen — er gehört zu keinem Planabend.');
      return;
    }
    await this.run(
      () => this.listData.removeItem(item.id as number),
      'Der Artikel konnte nicht entfernt werden.',
    );
    this.removal.set(null);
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
    this.listData.onEnter();
  }
}
