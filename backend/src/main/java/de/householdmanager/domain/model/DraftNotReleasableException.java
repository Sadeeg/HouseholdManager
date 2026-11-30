package de.householdmanager.domain.model;

/**
 * Fachfehler: Der Entwurf ist noch nicht freigebbar (409).
 *
 * <p>Grund: für ein Gericht fehlt das Rezept (AC22) oder der Entwurf
 * verstößt gegen eine Hausregel (AC25). Die Meldung nennt den Grund, damit
 * die Oberfläche ihn am Knopf zeigen kann.
 */
public class DraftNotReleasableException extends RuntimeException {

    public DraftNotReleasableException(String message) {
        super(message);
    }
}
