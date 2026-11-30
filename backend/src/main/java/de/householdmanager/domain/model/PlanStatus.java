package de.householdmanager.domain.model;

/**
 * Der Zustand eines Plans.
 *
 * <p>Genau ein Plan je Haushalt ist {@link #ACTIVE} — er endet an seinem
 * letzten Abend. Wird ein Nachfolger freigegeben, endet der bisherige Plan
 * ({@link #ENDED}) und bleibt als abgeschlossene Planperiode stehen
 * (Auswertung, AC50).
 */
public enum PlanStatus {

    /** Der aktive Plan des Haushalts. */
    ACTIVE,
    /** Der Plan ist abgeschlossen — er endete an seinem letzten Abend. */
    ENDED
}
