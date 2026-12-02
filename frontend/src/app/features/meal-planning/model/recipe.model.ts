/**
 * Datenmodell des Features „Essensplanung" — Rezepte (clientseitige Sicht).
 *
 * Die Abteilung (`RecipeCategory`) ist die feste Einteilung des Einkaufs und
 * steht im Backend als Enum; im Frontend als String-Literal. Die UI-Labels
 * stehen im Modell, damit die Anzeige sie nicht selbst erfindet.
 */

/** Die Abteilung einer Zutat — feste Einteilung des Einkaufs. */
export type RecipeCategory =
  | 'PRODUCE'
  | 'MEAT'
  | 'SEAFOOD'
  | 'DAIRY_EGGS'
  | 'GROCERIES'
  | 'DRINKS'
  | 'SPICES_PANTRY';

/** Alle Abteilungen in der Reihenfolge der Anzeige. */
export const RECIPE_CATEGORIES: readonly RecipeCategory[] = [
  'PRODUCE',
  'MEAT',
  'SEAFOOD',
  'DAIRY_EGGS',
  'GROCERIES',
  'DRINKS',
  'SPICES_PANTRY',
];

/** UI-Labels der Abteilungen (Begriffe des Issues). */
export const RECIPE_CATEGORY_LABELS: Record<RecipeCategory, string> = {
  PRODUCE: 'Obst & Gemüse',
  MEAT: 'Fleisch & Wurst',
  SEAFOOD: 'Fisch & Meeresfrüchte',
  DAIRY_EGGS: 'Milchprodukte & Eier',
  GROCERIES: 'Trockenware & Konserven',
  DRINKS: 'Getränke',
  SPICES_PANTRY: 'Gewürze & Vorrat',
};

/** Ein Rezept in der Listenansicht (ohne Zutaten). */
export interface RecipeSummary {
  readonly id: number;
  readonly title: string;
  /**
   * Die Quelle des Rezepts — `null`, wenn das Rezept ohne Webquelle aus dem
   * Gerichtstitel erzeugt wurde (Issue #45).
   */
  readonly sourceUrl: string | null;
  readonly baseServings: number;
  readonly activeMinutes: number;
  readonly totalMinutes: number;
  readonly categories: readonly RecipeCategory[];
  readonly totalPrice: number | null;
}

/** Eine Zutat eines gespeicherten Rezepts. */
export interface RecipeIngredient {
  readonly id: number | null;
  readonly name: string;
  readonly amount: number | null;
  readonly unit: string | null;
  readonly note: string | null;
  readonly price: number | null;
  readonly category: RecipeCategory | null;
}

/** Eine eigene Notiz zu einem Gericht. */
export interface RecipeNote {
  readonly id: number;
  readonly text: string;
  readonly createdAt: string;
}

/** Ein gespeichertes Rezept mit Zutaten und Notizen. */
export interface Recipe {
  readonly id: number;
  /**
   * Die Quelle des Rezepts — `null`, wenn das Rezept ohne Webquelle aus dem
   * Gerichtstitel erzeugt wurde (Issue #45).
   */
  readonly sourceUrl: string | null;
  readonly title: string;
  readonly baseServings: number;
  readonly activeMinutes: number;
  readonly totalMinutes: number;
  readonly sourceHint: string | null;
  readonly ingredients: readonly RecipeIngredient[];
  readonly notes: readonly RecipeNote[];
  readonly createdAt: string;
}

/** Eine vom Modell vorgeschlagene Zutat (noch unbestätigt). */
export interface IngredientProposal {
  readonly name: string;
  readonly amount: number | null;
  readonly unit: string | null;
  readonly note: string | null;
  readonly price: number | null;
  readonly category: RecipeCategory | null;
}

/**
 * Der Vorschlag des Modells zur Bestätigung (AC2).
 *
 * Der Vorschlag nennt Zutaten, Mengen, Zeiten, Abteilungen, Preise und
 * Hinweise. Quelltext und Modellantwort stehen nie darin.
 *
 * Die Quelle ist hier Pflicht: der Vorschlag entsteht aus der manuellen
 * Übernahme über eine URL (Issue #45) — dort bleibt die Quelle Pflicht.
 */
export interface RecipeImportProposal {
  readonly sourceUrl: string;
  readonly title: string | null;
  readonly baseServings: number | null;
  readonly activeMinutes: number | null;
  readonly totalMinutes: number | null;
  readonly sourceHint: string | null;
  readonly ingredients: readonly IngredientProposal[];
  readonly hints: readonly string[];
}

/**
 * Eine bestätigte Zutat — die korrigierten Angaben aus der Importbestätigung.
 *
 * Sie entspricht der Zutat, die gespeichert wird: der Name bleibt aus dem
 * Vorschlag, Menge, Einheit, Abteilung und Preis darf die Oberfläche korrigiert
 * haben (AC2).
 */
export interface ConfirmedIngredient {
  readonly name: string;
  readonly amount: number | null;
  readonly unit: string | null;
  readonly note: string | null;
  readonly price: number | null;
  readonly category: RecipeCategory | null;
}

/** Die bestätigten Angaben als Auftrag an das Backend. */
export interface RecipeSaveData {
  readonly sourceUrl: string;
  readonly title: string;
  readonly baseServings: number;
  readonly activeMinutes: number;
  readonly totalMinutes: number;
  readonly sourceHint: string | null;
  readonly ingredients: readonly ConfirmedIngredient[];
  /**
   * Hinweise des Modells werden als eigene Notizen am Rezept gespeichert —
   * das Backend kennt kein separates Feld für die Vorschlagshinweise.
   */
  readonly notes: readonly string[];
}

/** Grenzen des Backends — die Oberfläche meldet die Grenze, statt zu kürzen. */
export const RECIPE_URL_MAX_LENGTH = 1000;
export const RECIPE_TITLE_MAX_LENGTH = 300;
export const RECIPE_NOTE_MAX_LENGTH = 2000;

/** Der Hinweis für ein Rezept ohne Webquelle (Issue #45). */
export const RECIPE_WITHOUT_SOURCE_LABEL = 'Ohne Webquelle';

/**
 * Die Anzeige der Quelle eines Rezepts.
 *
 * Ein Rezept ohne Webquelle (aus dem Gerichtstitel erzeugt) trägt keine
 * Adresse — die Anzeige nennt das statt eines leeren Absatzes.
 */
export function formatSource(sourceUrl: string | null): string {
  return sourceUrl === null || sourceUrl.trim() === '' ? RECIPE_WITHOUT_SOURCE_LABEL : sourceUrl;
}

/**
 * Filtert die Rezepte nach Suchtext und Abteilung (AC6).
 *
 * Der Suchtext trifft den Titel und die Quell-URL; leerer Text passt auf
 * alles. Die Abteilungsfilterung ist ein Oder über die Abteilungen des
 * Rezepts — ein Rezept ohne Abteilung passt nur bei „alle Abteilungen".
 *
 * Ein Rezept ohne Webquelle (Quelle `null`) trifft eine Suche nach einer
 * Adresse nie — es hat keine (Issue #45).
 */
export function filterRecipes(
  recipes: readonly RecipeSummary[],
  search: string,
  category: RecipeCategory | null,
): RecipeSummary[] {
  const needle = search.trim().toLowerCase();
  return recipes.filter((recipe) => {
    if (category !== null && !recipe.categories.includes(category)) {
      return false;
    }
    if (needle === '') {
      return true;
    }
    const source = recipe.sourceUrl;
    return (
      recipe.title.toLowerCase().includes(needle) ||
      (source !== null && source.toLowerCase().includes(needle))
    );
  });
}

/** Prüft eine Quell-URL — leer oder ohne http(s) ist kein gültiger Auftrag. */
export function isUsableSourceUrl(value: string): boolean {
  const trimmed = value.trim();
  if (trimmed.length === 0) {
    return false;
  }
  return /^https?:\/\/.+/i.test(trimmed);
}
