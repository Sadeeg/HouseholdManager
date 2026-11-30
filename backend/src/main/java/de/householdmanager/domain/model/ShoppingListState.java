package de.householdmanager.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Der Abhakzustand eines abgeleiteten Einkaufsartikels.
 *
 * <p>Die abgeleiteten Artikel (aus dem aktiven Plan) haben keine eigene Zeile
 * in der Einkaufsliste — ihr Zustand steht hier. Der Zustand gehört zur
 * Planperiode ({@code periodStart}): er bleibt sichtbar, bis der aktive Plan
 * wechselt (AC54).
 */
public record ShoppingListState(
        Long id,
        long householdId,
        LocalDate periodStart,
        long planEntryId,
        long ingredientId,
        BigDecimal boughtAmount,
        Instant boughtAt) {
}
