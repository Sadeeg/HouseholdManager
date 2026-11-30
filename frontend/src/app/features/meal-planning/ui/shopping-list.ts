import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';

import { RECIPE_CATEGORY_LABELS, RecipeCategory } from '../model/recipe.model';
import { ShoppingListCategorySum, ShoppingListItem } from '../model/shopping-list.model';
import { formatAmount, formatEuro } from '../model/format.model';

/**
 * Dumb Component (UI-Schicht): die Einkaufsliste nach Abteilungen.
 *
 * Je Abteilung die Artikel mit Menge und Preis, darunter die Abteilungssumme;
 * am Ende die Gesamtsumme. Die Summen kommen vom Server — die Anzeige
 * rechnet nicht selbst (AC39).
 *
 * Ein abgehakter Artikel bleibt sichtbar und trägt den Vermerk „besorgt"
 * (AC54). Eigene Artikel lassen sich entfernen (AC53), abgeleitete nicht.
 *
 * Das Component kennt kein Backend: die Liste kommt per Input, die Aktionen
 * gehen per Output heraus.
 */
@Component({
  selector: 'app-shopping-list',
  template: `
    @if (items().length === 0) {
      <p class="mp-empty" role="status">
        Nichts zu kaufen. Der aktive Plan liefert keine Zutaten — oder der Vorrat deckt sie vollständig ab.
      </p>
    } @else {
      @for (group of groups(); track group.category) {
        <section class="mp-card">
          <h3 class="mp-section-title">{{ categoryLabel(group.category) }}</h3>
          <table class="mp-table">
            <thead>
              <tr>
                <th scope="col">Artikel</th>
                <th scope="col">Menge</th>
                <th scope="col" class="mp-num">Preis</th>
                <th scope="col">Aktionen</th>
              </tr>
            </thead>
            <tbody>
              @for (item of group.items; track item.id ?? item.name) {
                <tr>
                  <td>
                    {{ item.name }}
                    @if (item.checked) {
                      <span class="hm-badge hm-badge--neutral">besorgt</span>
                    }
                    @if (item.own) {
                      <span class="hm-badge hm-badge--admin">Eigener Artikel</span>
                    }
                  </td>
                  <td class="mp-mono">{{ amountOf(item) }}</td>
                  <td class="mp-num">{{ formatEuro(item.price) }}</td>
                  <td>
                    <div class="mp-actions">
                      @if (!item.checked) {
                        <button
                          type="button"
                          class="hm-button hm-button--secondary"
                          [disabled]="busy()"
                          (click)="checkRequested.emit(item)"
                        >
                          Abhaken
                        </button>
                      }
                      @if (item.own) {
                        <button
                          type="button"
                          class="hm-button hm-button--danger"
                          [disabled]="busy()"
                          (click)="removeRequested.emit(item)"
                        >
                          Entfernen
                        </button>
                      }
                    </div>
                  </td>
                </tr>
              }
            </tbody>
          </table>
          <p class="mp-list__meta">Summe {{ formatEuro(sumOf(group.category)) }}</p>
        </section>
      }

      <p class="mp-list__meta">Gesamtsumme {{ formatEuro(total()) }}</p>
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ShoppingList {
  /** Die Artikel der Einkaufsliste. */
  readonly items = input.required<readonly ShoppingListItem[]>();
  /** Die Summen je Abteilung — vom Server berechnet (AC39). */
  readonly categorySums = input<readonly ShoppingListCategorySum[]>([]);
  /** Die Summe der ganzen Liste. */
  readonly total = input<number | null>(null);
  /** True, solange eine Aktion läuft. */
  readonly busy = input<boolean>(false);

  readonly checkRequested = output<ShoppingListItem>();
  readonly removeRequested = output<ShoppingListItem>();

  protected readonly categoryLabels = RECIPE_CATEGORY_LABELS;

  protected readonly formatEuro = formatEuro;

  /**
   * Die Artikel je Abteilung.
   *
   * Die Reihenfolge folgt den Abteilungssummen des Servers; Artikel ohne
   * Abteilung stehen am Ende.
   */
  protected groups(): { category: RecipeCategory | null; items: ShoppingListItem[] }[] {
    const byCategory = new Map<RecipeCategory | null, ShoppingListItem[]>();
    for (const item of this.items()) {
      const existing = byCategory.get(item.category);
      if (existing === undefined) {
        byCategory.set(item.category, [item]);
      } else {
        existing.push(item);
      }
    }

    const ordered: (RecipeCategory | null)[] = [
      ...this.categorySums().map((sum) => sum.category),
      ...[...byCategory.keys()].filter(
        (category) => !this.categorySums().some((sum) => sum.category === category),
      ),
    ];

    return ordered
      .filter((category) => byCategory.has(category))
      .map((category) => ({ category, items: byCategory.get(category) ?? [] }));
  }

  protected categoryLabel(category: RecipeCategory | null): string {
    return category === null ? 'Ohne Abteilung' : this.categoryLabels[category];
  }

  protected amountOf(item: ShoppingListItem): string {
    const amount = formatAmount(item.amount);
    if (item.unit === null || item.unit === '') {
      return amount;
    }
    return `${amount} ${item.unit}`;
  }

  /** Die Summe einer Abteilung — aus den Summen des Servers. */
  protected sumOf(category: RecipeCategory | null): number | null {
    const sum = this.categorySums().find((entry) => entry.category === category);
    return sum?.sum ?? null;
  }
}
