package de.householdmanager.domain.model;

/**
 * Fachfehler: Die Verbrauchsbuchung bucht mehr ab, als vorhanden ist (400).
 *
 * <p>Die Meldung nennt den Artikel (AC49) — die Oberfläche zeigt, welcher
 * Bestand zu klein ist.
 */
public class PantryStockExceededException extends RuntimeException {

    public PantryStockExceededException(String message) {
        super(message);
    }
}
