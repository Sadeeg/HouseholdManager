package de.householdmanager.domain.model;

/**
 * Fachfehler: Der Vorratsartikel existiert nicht (in diesem Haushalt).
 *
 * <p>Der eingehende Adapter übersetzt den Fehler in 404.
 */
public class PantryStockNotFoundException extends RuntimeException {

    public PantryStockNotFoundException(String message) {
        super(message);
    }
}
