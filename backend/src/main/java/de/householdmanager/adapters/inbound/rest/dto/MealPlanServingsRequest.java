package de.householdmanager.adapters.inbound.rest.dto;

import jakarta.validation.constraints.Min;

/**
 * Eingehendes DTO: die Portionszahl eines Gerichts (AC19).
 */
public record MealPlanServingsRequest(
        @Min(value = 1, message = "Die Portionszahl muss mindestens 1 betragen.")
        int servings) {
}
