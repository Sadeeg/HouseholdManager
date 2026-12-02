package de.householdmanager.domain.model;

/**
 * Fachfehler: Kein Modellzugang (kein Schlüssel hinterlegt oder das Modell
 * nicht erreichbar).
 *
 * <p>Der eingehende Adapter übersetzt den Fehler in 503. Ein fehlender
 * Schlüssel ist kein Eingabefehler des Nutzers, sondern eine fehlende
 * Konfiguration — die betroffene Funktion (Importvorschlag, Entwurf) meldet
 * 503, damit die Oberfläche den Ausfall vom Fall „keine Treffer"
 * unterscheiden kann.
 *
 * <p>Die Meldung nennt weder Schlüssel noch Modellantwort.
 */
public class ModelUnavailableException extends RuntimeException {

    public ModelUnavailableException(String message) {
        super(message);
    }

    public ModelUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
