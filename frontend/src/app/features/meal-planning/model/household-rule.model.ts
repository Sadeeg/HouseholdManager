/**
 * Datenmodell des Features „Essensplanung" — Hausregeln.
 *
 * Eine Regelart ohne Wert wirkt nicht auf die Prüfung (AC12): das Backend
 * speichert sie dann nicht. Die Oberfläche zeigt am Feld, dass die Regel
 * gerade nicht wirkt.
 */

/** Die sieben Regelarten des Haushalts. */
export type RuleType =
  | 'EXCLUDE_INGREDIENT'
  | 'MAX_MEAT_DAYS'
  | 'MAX_ACTIVE_MINUTES'
  | 'MAX_BUDGET'
  | 'REPEAT_DISTANCE'
  | 'MIN_FISH_DAYS'
  | 'MIN_VEGETARIAN_DAYS';

/** Alle Regelarten in der Reihenfolge der Anzeige. */
export const RULE_TYPES: readonly RuleType[] = [
  'EXCLUDE_INGREDIENT',
  'MAX_MEAT_DAYS',
  'MAX_ACTIVE_MINUTES',
  'MAX_BUDGET',
  'REPEAT_DISTANCE',
  'MIN_FISH_DAYS',
  'MIN_VEGETARIAN_DAYS',
];

/** UI-Labels der Regelarten (Begriffe des Issues). */
export const RULE_LABELS: Record<RuleType, string> = {
  EXCLUDE_INGREDIENT: 'Ausgeschlossene Zutaten',
  MAX_MEAT_DAYS: 'Höchste Zahl der Fleischtage',
  MAX_ACTIVE_MINUTES: 'Höchste aktive Zeit je Abend',
  MAX_BUDGET: 'Höchstes Wochenbudget',
  REPEAT_DISTANCE: 'Wiederholungsabstand',
  MIN_FISH_DAYS: 'Mindestzahl der Fischtage',
  MIN_VEGETARIAN_DAYS: 'Mindestzahl der vegetarischen Tage',
};

/** Einheit der Regel — steht am Feld, damit die Zahl lesbar bleibt. */
export const RULE_UNITS: Record<RuleType, string> = {
  EXCLUDE_INGREDIENT: '',
  MAX_MEAT_DAYS: 'Abende',
  MAX_ACTIVE_MINUTES: 'Minuten',
  MAX_BUDGET: 'Euro',
  REPEAT_DISTANCE: 'Tage',
  MIN_FISH_DAYS: 'Abende',
  MIN_VEGETARIAN_DAYS: 'Abende',
};

/** Eine Hausregel des Haushalts. */
export interface HouseholdRule {
  readonly ruleType: RuleType;
  /** Der Zahlenwert — null, wenn die Regel keinen Wert hat. */
  readonly numericValue: number | null;
  readonly textValue: string | null;
  /** Die ausgeschlossenen Zutaten (nur bei `EXCLUDE_INGREDIENT`). */
  readonly exclusions: readonly string[];
}

/** Die gesendete Form einer Regel. */
export interface HouseholdRuleDraft {
  readonly ruleType: RuleType;
  readonly numericValue: number | null;
  readonly textValue: string | null;
  readonly exclusions: readonly string[];
}

/** Grenze der Ausschlussliste (Backend: höchstens 50 Zutaten). */
export const MAX_EXCLUSIONS = 50;

/** Grenze eines Zutatennamens in der Ausschlussliste (Backend: 200 Zeichen). */
export const MAX_EXCLUSION_NAME_LENGTH = 200;
