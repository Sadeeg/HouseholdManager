package de.householdmanager.domain.model;

import java.math.BigDecimal;

/**
 * Eine Zeile der Einkaufsliste.
 *
 * <p>Die Zeile kann aus dem aktiven Plan abgeleitet sein (dann trägt sie
 * {@code planEntryId} und {@code ingredientId}) oder ein eigener Artikel sein
 * (dann trägt sie {@code itemId}). Abgehakte Zeilen bleiben sichtbar, bis der
 * aktive Plan wechselt (AC54).
 */
public record ShoppingListLine(
        String name,
        BigDecimal amount,
        String unit,
        BigDecimal price,
        RecipeCategory category,
        Long itemId,
        Long planEntryId,
        Long ingredientId,
        boolean checked,
        BigDecimal boughtAmount) {

    /** Ist die Zeile aus dem aktiven Plan abgeleitet? */
    public boolean derived() {
        return itemId == null;
    }

    /** Dieselbe Zeile mit der Restmenge nach dem Vorratsabzug. */
    public ShoppingListLine withAmount(BigDecimal remaining) {
        return new ShoppingListLine(name, remaining, unit, price, category, itemId, planEntryId,
                ingredientId, checked, boughtAmount);
    }
}
