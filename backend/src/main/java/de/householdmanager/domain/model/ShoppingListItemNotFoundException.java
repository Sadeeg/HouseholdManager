package de.householdmanager.domain.model;

/**
 * Fachfehler: Der eigene Einkaufsartikel existiert nicht (in diesem
 * Haushalt).
 *
 * <p>Der eingehende Adapter übersetzt den Fehler in 404.
 */
public class ShoppingListItemNotFoundException extends RuntimeException {

    public ShoppingListItemNotFoundException(String message) {
        super(message);
    }
}
