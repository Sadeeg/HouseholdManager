package de.householdmanager.domain.model;

import java.math.BigDecimal;

/**
 * Der Vorratsbestand eines Haushalts.
 *
 * <p>Je Haushalt gibt es einen Bestand je (Name, Einheit). Der Bestand
 * verändert sich nur über Abhaken, Verbrauchsbuchung und Korrektur — ein
 * Löschen verändert ihn nicht.
 */
public record PantryStock(
        Long id,
        long householdId,
        String name,
        BigDecimal amount,
        String unit,
        java.time.Instant updatedAt) {
}
