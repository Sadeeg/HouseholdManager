package de.householdmanager.domain.model;

/**
 * Fachfehler: Für diese Quell-URL gibt es im Haushalt bereits ein Rezept.
 *
 * <p>Der eingehende Adapter übersetzt den Fehler in 409 (Doppelablage).
 * Die Meldung nennt nur die Quelle, nicht den Inhalt des gespeicherten
 * Rezepts.
 */
public class DuplicateRecipeSourceException extends RuntimeException {

    public DuplicateRecipeSourceException(String message) {
        super(message);
    }
}
