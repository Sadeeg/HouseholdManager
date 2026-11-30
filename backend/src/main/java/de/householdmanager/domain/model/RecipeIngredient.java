package de.householdmanager.domain.model;

import java.math.BigDecimal;

/**
 * Eine Zutat eines Rezepts.
 *
 * <p>{@code amount} ist die Menge in {@code unit}; fehlt die Zahl, bleibt die
 * Zutat unverändert. {@code price} ist der Anteilpreis der Zutat je Rezept
 * (Euro) — er wird mit dem Portionsfaktor skaliert. {@code category} ist die
 * Abteilung des Einkaufs (Obst &amp; Gemüse, Fleisch &amp; Wurst …).
 */
public record RecipeIngredient(
        Long id,
        Long recipeId,
        String name,
        BigDecimal amount,
        String unit,
        String note,
        BigDecimal price,
        RecipeCategory category,
        int position) {
}
