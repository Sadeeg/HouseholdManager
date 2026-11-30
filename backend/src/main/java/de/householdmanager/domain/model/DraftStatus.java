package de.householdmanager.domain.model;

/**
 * Der Zustand eines Planentwurfs.
 *
 * <p>{@code OPEN → RELEASED} oder {@code OPEN → DISCARDED}. Verworfene
 * Entwürfe verschwinden aus der offenen Liste (AC30), bleiben aber stehen —
 * aus ihnen zählt die Auswertung die verworfenen Entwürfe (AC50).
 */
public enum DraftStatus {

    /** Der Entwurf wartet auf die Freigabe. */
    OPEN,
    /** Der Entwurf wurde freigegeben und ist zum aktiven Plan geworden. */
    RELEASED,
    /** Der Entwurf wurde verworfen. */
    DISCARDED
}
