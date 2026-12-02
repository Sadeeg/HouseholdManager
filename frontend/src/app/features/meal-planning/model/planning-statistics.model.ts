/**
 * Datenmodell des Features „Essensplanung" — Auswertung.
 *
 * Je abgeschlossener Planperiode weist die Auswertung Budget-Auslastung,
 * Einkaufsvolumen und die Zahl der verworfenen Entwürfe aus (AC50).
 */

/** Die Werte einer abgeschlossenen Planperiode. */
export interface PlanningStatistics {
  readonly periodStart: string;
  readonly periodEnd: string;
  readonly planValue: number | null;
  readonly budget: number | null;
  /** Die Budget-Auslastung — je nach Backend in Prozent oder als Faktor. */
  readonly budgetUsage: number | null;
  readonly purchaseVolume: number | null;
  readonly discardedDrafts: number;
}
