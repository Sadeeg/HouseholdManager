package de.householdmanager.adapters.inbound.rest.dto;

/**
 * Eingehendes DTO: zwei Abende, die getauscht werden (AC34).
 */
public record MealPlanSwapRequest(
        Long firstEntryId,
        Long secondEntryId) {
}
