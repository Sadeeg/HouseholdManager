package de.householdmanager.domain.model;

/**
 * Die Arten der Hausregeln.
 *
 * <p>Jede Regelart hat höchstens einen Wert je Haushalt. Eine Regelart ohne
 * Wert wirkt nicht auf die Prüfung (AC12) — sie ist dann schlicht nicht
 * gesetzt.
 */
public enum RuleType {

    /** Ausgeschlossene Zutaten (Mehrfachauswahl). */
    EXCLUDE_INGREDIENT,
    /** Höchste Zahl der Fleischtage je Woche. */
    MAX_MEAT_DAYS,
    /** Höchste aktive Zeit je Abend (Minuten). */
    MAX_ACTIVE_MINUTES,
    /** Höchstes Wochenbudget (Euro). */
    MAX_BUDGET,
    /** Wiederholungsabstand: Tage, bevor ein Gericht wiederholt wird. */
    REPEAT_DISTANCE,
    /** Mindestzahl der Fischtage je Woche. */
    MIN_FISH_DAYS,
    /** Mindestzahl der vegetarischen Tage je Woche. */
    MIN_VEGETARIAN_DAYS
}
