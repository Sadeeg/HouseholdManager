package de.householdmanager.adapters.inbound.rest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Eingehendes DTO: eine eigene Notiz zu einem Gericht.
 */
public record RecipeNoteRequest(
        @NotBlank(message = "Eine Notiz ist erforderlich.")
        @Size(max = 2000, message = "Die Notiz ist zu lang.")
        String text) {
}
