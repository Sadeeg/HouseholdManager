package de.householdmanager.domain.model;

/**
 * Fachfehler: Der eigene Einkaufsartikel ist unbrauchbar (400).
 *
 * <p>Ein eigener Artikel ohne Bezeichnung wird abgelehnt und benannt (AC46).
 */
public class InvalidShoppingListItemException extends RuntimeException {

    public InvalidShoppingListItemException(String message) {
        super(message);
    }
}
