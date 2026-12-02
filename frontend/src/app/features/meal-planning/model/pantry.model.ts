/**
 * Datenmodell des Features „Essensplanung" — Vorratsbestand.
 *
 * Der Bestand verändert sich nur über Abhaken, Verbrauchsbuchung und
 * Korrektur; ein Löschen verändert ihn nicht (AC53).
 */

/** Ein Bestandsartikel. */
export interface PantryStock {
  readonly id: number;
  readonly name: string;
  readonly amount: number;
  readonly unit: string | null;
  readonly updatedAt: string;
}

/** Die Angaben eines neuen Bestandsartikels. */
export interface PantryStockDraft {
  readonly name: string;
  readonly amount: number | null;
  readonly unit: string | null;
}

/** Grenzen des Backends für Bestandsartikel. */
export const PANTRY_NAME_MAX_LENGTH = 200;
export const PANTRY_UNIT_MAX_LENGTH = 50;
