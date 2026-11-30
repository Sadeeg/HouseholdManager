/**
 * Datenmodell des Features „Essensplanung" — aktiver Plan und Entwürfe.
 *
 * Der aktive Plan umfasst sieben Abende (AC36). Entwürfe tragen ihren
 * Prüfstand: Verstöße und fehlende Rezepte stehen am Entwurf, damit er
 * sein Ergebnis behält, wenn sich die Hausregeln ändern (AC13).
 */

/** Der Zustand eines Entwurfs. */
export type MealPlanDraftStatus = 'OPEN' | 'RELEASED' | 'DISCARDED';

/** Ein Abend im aktiven Plan. */
export interface MealPlanEntry {
  readonly id: number;
  readonly planDate: string;
  readonly recipeId: number | null;
  readonly title: string;
  readonly servings: number;
  readonly activeMinutes: number;
  /** True, wenn der Abend als ausgefallen markiert wurde (AC35). */
  readonly skipped: boolean;
}

/** Der aktive Plan eines Haushalts. */
export interface MealPlan {
  readonly id: number;
  readonly periodStart: string;
  readonly periodEnd: string;
  readonly planValue: number | null;
  /** Der Termin, an dem der nächste Entwurf entsteht. */
  readonly nextDraftDate: string | null;
  readonly entries: readonly MealPlanEntry[];
}

/** Ein Abend eines Entwurfs. */
export interface MealPlanDraftEntry {
  readonly id: number;
  readonly planDate: string;
  readonly recipeId: number | null;
  readonly title: string;
  readonly sourceUrl: string | null;
  readonly servings: number;
  /** True, wenn für dieses Gericht noch kein Rezept gespeichert ist (AC20). */
  readonly recipeMissing: boolean;
  readonly activeMinutes: number;
}

/** Ein Regelverstoß eines Entwurfs (AC24). */
export interface MealPlanDraftViolation {
  readonly id: number | null;
  readonly ruleType: string;
  readonly message: string;
}

/** Ein Entwurf mit seinen Abenden und Verstößen. */
export interface MealPlanDraft {
  readonly id: number;
  readonly status: MealPlanDraftStatus;
  readonly periodStart: string;
  readonly periodEnd: string;
  readonly planValue: number | null;
  readonly netValue: number | null;
  readonly meatDays: number;
  readonly fishDays: number;
  readonly vegetarianDays: number;
  readonly entries: readonly MealPlanDraftEntry[];
  readonly violations: readonly MealPlanDraftViolation[];
}

/**
 * Ist der Entwurf freigebbar?
 *
 * Freigabe ist gesperrt, solange ein Rezept fehlt (AC22) oder ein Verstoß
 * offen ist (AC25). Der Grund steht am Knopf.
 */
export function draftReleaseBlocker(draft: MealPlanDraft): string | null {
  const missing = draft.entries.filter((entry) => entry.recipeMissing).length;
  if (missing > 0) {
    return missing === 1
      ? 'Für 1 Gericht fehlt noch das Rezept.'
      : `Für ${missing} Gerichte fehlt noch das Rezept.`;
  }
  const violations = draft.violations.length;
  if (violations === 1) {
    return '1 Verstoß ist offen.';
  }
  if (violations > 1) {
    return `${violations} Verstöße sind offen.`;
  }
  return null;
}

/** Ist der Entwurf freigebbar? */
export function isReleasable(draft: MealPlanDraft): boolean {
  return draftReleaseBlocker(draft) === null;
}
