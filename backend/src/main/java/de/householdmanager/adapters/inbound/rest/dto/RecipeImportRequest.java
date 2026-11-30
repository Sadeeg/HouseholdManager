package de.householdmanager.adapters.inbound.rest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Eingehendes DTO: die Quell-URL, aus der ein Rezept übernommen werden soll.
 *
 * <p>Die URL ist das einzige Pflichtfeld der Übernahme (AC1). Das leere Feld
 * ergibt 400 — der eingehende Adapter schützt die API, der Use Case prüft
 * zusätzlich das Schema der Quelle.
 */
public record RecipeImportRequest(
        @NotBlank(message = "Eine Quell-URL ist erforderlich.")
        @Size(max = 1000, message = "Die Quell-URL ist zu lang.")
        String sourceUrl) {
}
