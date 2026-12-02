import { HttpErrorResponse } from '@angular/common/http';

/**
 * Übersetzt einen Fehler des Backends in einen deutschen, allgemeinen Hinweis.
 *
 * Das Backend antwortet mit `ProblemDetail`. Dessen `detail` nennt manchmal
 * den Artikelnamen (Verbrauch über Bestand) — der Rohtext des Modells oder
 * der Quelle erscheint aber nie in der Antwort. Die Oberfläche formuliert
 * ihre Meldungen selbst: der Text entsteht hier aus dem Fehlerstatus und
 * einem Kontext, nicht aus dem Backend-Text.
 */
export interface ApiErrorTexts {
  /** Was geschehen sollte (z. B. „Die Rezepte konnten nicht geladen werden.“). */
  readonly action: string;
  /** Zusatz bei gesperrter Aktion (409). */
  readonly conflict?: string;
  /** Zusatz bei ungültiger Eingabe (400). */
  readonly invalid?: string;
  /** Zusatz bei fehlendem Zugang zum Vorschlagsmodell (503). */
  readonly unavailable?: string;
}

/** Der Fehlerstatus, falls die Antwort ein Fehler war. */
export function errorStatus(error: unknown): number | null {
  return error instanceof HttpErrorResponse ? error.status : null;
}

/** Der Fehlertext der Oberfläche — allgemein, ohne Rohtext des Modells. */
export function apiErrorMessage(error: unknown, texts: ApiErrorTexts): string {
  const status = errorStatus(error);
  switch (status) {
    case 400:
      return texts.invalid ?? `${texts.action} Die Angaben wurden nicht angenommen.`;
    case 401:
    case 403:
      return `${texts.action} Dafür fehlt dir die Berechtigung.`;
    case 404:
      return `${texts.action} Der Eintrag wurde nicht gefunden.`;
    case 409:
      return texts.conflict ?? `${texts.action} Die Aktion ist gesperrt.`;
    case 503:
      return texts.unavailable ?? `${texts.action} Der Vorschlagsdienst ist gerade nicht erreichbar.`;
    default:
      return `${texts.action} Bitte später erneut versuchen.`;
  }
}
