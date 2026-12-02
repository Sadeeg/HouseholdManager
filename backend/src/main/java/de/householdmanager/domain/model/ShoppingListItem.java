package de.householdmanager.domain.model;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Ein eigener Einkaufsartikel eines Haushalts.
 *
 * <p>Die eigenen Artikel sind der einzige eigene Teil der Einkaufsliste: sie
 * überstehen den Wechsel des aktiven Plans (AC42) und werden getrennt
 * gelöscht, ohne den Vorratsbestand zu verändern (AC53).
 */
public record ShoppingListItem(
        Long id,
        long householdId,
        String name,
        BigDecimal amount,
        String unit,
        BigDecimal price,
        RecipeCategory category,
        boolean checked,
        Instant checkedAt,
        Instant createdAt) {
}
