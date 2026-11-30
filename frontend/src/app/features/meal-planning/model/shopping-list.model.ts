/**
 * Datenmodell des Features „Essensplanung" — Einkaufsliste.
 *
 * Die Liste ist eine Ableitung: aktiver Plan + eigene Artikel − Vorratsbestand.
 * Eigene Artikel (`own`) sind der einzige eigene Teil und überstehen den
 * Planwechsel (AC42).
 *
 * Abgeleitete Artikel tragen keine eigene Kennung — sie werden über
 * Planabend und Zutat bezeichnet. Deshalb ist die Kennung nullable.
 */

import { RecipeCategory } from './recipe.model';

/** Ein Artikel auf der Einkaufsliste. */
export interface ShoppingListItem {
  /** Die Kennung — nur bei eigenen Artikeln; abgeleitete Artikel haben keine. */
  readonly id: number | null;
  readonly name: string;
  readonly amount: number | null;
  readonly unit: string | null;
  readonly price: number | null;
  readonly category: RecipeCategory | null;
  /** True, wenn der Artikel als „besorgt" markiert ist (AC43). */
  readonly checked: boolean;
  /** True, wenn es ein eigener Artikel ist (AC41). */
  readonly own: boolean;
  /** Bezug zum Planeintrag — null bei eigenen Artikeln. */
  readonly planEntryId: number | null;
  /** Bezug zur Zutat des Rezepts — null bei eigenen Artikeln. */
  readonly ingredientId: number | null;
}

/** Die Summe einer Abteilung. */
export interface ShoppingListCategorySum {
  readonly category: RecipeCategory;
  readonly sum: number | null;
}

/** Die Einkaufsliste eines Haushalts. */
export interface ShoppingList {
  readonly items: readonly ShoppingListItem[];
  readonly categorySums: readonly ShoppingListCategorySum[];
  readonly total: number | null;
  readonly periodStart: string | null;
}

/** Die Angaben eines eigenen Einkaufsartikels (AC41, AC46). */
export interface ShoppingListItemDraft {
  readonly name: string;
  readonly amount: number | null;
  readonly unit: string | null;
  readonly price: number | null;
  readonly category: RecipeCategory | null;
}

/** Grenzen des Backends für eigene Artikel. */
export const SHOPPING_ITEM_NAME_MAX_LENGTH = 200;
export const SHOPPING_ITEM_UNIT_MAX_LENGTH = 50;
