package de.householdmanager.adapters.inbound.rest.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * Eingehendes DTO: die Änderung eines Gerichts im aktiven Plan — die
 * Portionszahl und/oder ein anderes Gericht (AC52).
 *
 * <p>Ein Gericht wird durch ein vorhandenes Rezept ersetzt ({@code recipeId})
 * oder durch eine Quelle, die übernommen wird ({@code sourceUrl}).
 */
public record MealPlanEntryReplacementRequest(
        @Min(value = 1, message = "Die Portionszahl muss mindestens 1 betragen.")
        Integer servings,
        Long recipeId,
        @Size(max = 1000, message = "Die Quell-URL ist zu lang.")
        String sourceUrl) {
}
