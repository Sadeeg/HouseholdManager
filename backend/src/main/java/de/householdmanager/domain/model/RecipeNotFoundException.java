package de.householdmanager.domain.model;

/**
 * Fachfehler: Das Rezept existiert nicht (in diesem Haushalt).
 *
 * <p>Der eingehende Adapter übersetzt den Fehler in 404.
 */
public class RecipeNotFoundException extends RuntimeException {

    public RecipeNotFoundException(String message) {
        super(message);
    }
}
