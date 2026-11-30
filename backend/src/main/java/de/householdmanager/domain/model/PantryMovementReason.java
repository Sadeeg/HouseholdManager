package de.householdmanager.domain.model;

/**
 * Der Grund einer Bestandsbuchung.
 *
 * <p>{@code BOUGHT} (Zugang beim Abhaken), {@code CONSUMED} (Abgang über die
 * Verbrauchsbuchung) und {@code CORRECTED} (Korrektur von Hand).
 */
public enum PantryMovementReason {

    /** Zugang: der Artikel wurde besorgt. */
    BOUGHT,
    /** Abgang: der Artikel wurde verbraucht. */
    CONSUMED,
    /** Korrektur: der Bestand wurde von Hand berichtigt. */
    CORRECTED
}
