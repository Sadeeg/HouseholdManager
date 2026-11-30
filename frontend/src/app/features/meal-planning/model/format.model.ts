/**
 * Formatierung der Anzeige — Währung, Mengen, Datum, Dauer.
 *
 * Die Anzeige spricht Deutsch; alle Zahlen erscheinen in Monospace (Design-DNA).
 * Die Formatierung gehört ins Modell, damit Anzeige und Berechnung dieselbe
 * Sprache sprechen.
 */

const EURO = new Intl.NumberFormat('de-DE', { style: 'currency', currency: 'EUR' });

const MENGE = new Intl.NumberFormat('de-DE', { maximumFractionDigits: 2 });

const GANZZAHL = new Intl.NumberFormat('de-DE', { maximumFractionDigits: 0 });

/** Ein Betrag in Euro — „12,50 €". Ohne Wert: ein Gedankenstrich. */
export function formatEuro(value: number | null | undefined): string {
  if (value === null || value === undefined) {
    return '—';
  }
  return EURO.format(value);
}

/** Eine Menge — „1,5 l". Ohne Wert: ein Gedankenstrich. */
export function formatAmount(value: number | null | undefined): string {
  if (value === null || value === undefined) {
    return '—';
  }
  return MENGE.format(value);
}

/** Eine ganze Zahl — Portionen, Tage, Abende. */
export function formatCount(value: number | null | undefined): string {
  if (value === null || value === undefined) {
    return '—';
  }
  return GANZZAHL.format(value);
}

/** Das Datum „2026-03-02" als „02.03.2026". */
export function formatDate(value: string | null | undefined): string {
  if (!value) {
    return '—';
  }
  const [year, month, day] = value.split('-');
  if (!year || !month || !day) {
    return value;
  }
  return `${day}.${month}.${year}`;
}

/** Die Zeitangabe „95" als „1 h 35 min". */
export function formatDuration(minutes: number | null | undefined): string {
  if (minutes === null || minutes === undefined) {
    return '—';
  }
  if (minutes < 60) {
    return `${GANZZAHL.format(minutes)} min`;
  }
  const hours = Math.floor(minutes / 60);
  const rest = minutes % 60;
  return rest === 0 ? `${GANZZAHL.format(hours)} h` : `${GANZZAHL.format(hours)} h ${GANZZAHL.format(rest)} min`;
}
