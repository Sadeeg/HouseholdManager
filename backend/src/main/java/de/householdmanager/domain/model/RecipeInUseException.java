package de.householdmanager.domain.model;

/**
 * Fachfehler: Das Rezept steht in einem aktiven Plan oder in einem offenen
 * Entwurf — das Löschen ist gesperrt (AC51).
 *
 * <p>Der eingehende Adapter übersetzt den Fehler in 409.
 */
public class RecipeInUseException extends RuntimeException {

    public RecipeInUseException(String message) {
        super(message);
    }
}
