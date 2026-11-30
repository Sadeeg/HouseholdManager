package de.householdmanager.domain.model;

/**
 * Fachfehler: Der Planentwurf existiert nicht (in diesem Haushalt).
 *
 * <p>Der eingehende Adapter übersetzt den Fehler in 404.
 */
public class MealPlanDraftNotFoundException extends RuntimeException {

    public MealPlanDraftNotFoundException(String message) {
        super(message);
    }
}
