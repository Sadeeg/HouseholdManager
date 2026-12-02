package de.householdmanager.domain.model;

/**
 * Fachfehler: Die Angaben eines Rezepts sind ungültig.
 *
 * <p>Der eingehende Adapter übersetzt den Fehler in 400. Der Import ist ein
 * Ganzes: ein Rezept mit ungültigen Angaben entsteht gar nicht.
 */
public class InvalidRecipeException extends RuntimeException {

    public InvalidRecipeException(String message) {
        super(message);
    }
}
