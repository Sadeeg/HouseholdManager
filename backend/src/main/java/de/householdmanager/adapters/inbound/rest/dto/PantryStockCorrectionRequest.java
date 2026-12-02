package de.householdmanager.adapters.inbound.rest.dto;

import java.math.BigDecimal;
import jakarta.validation.constraints.DecimalMin;

/**
 * Eingehendes DTO: die Korrektur eines Bestands von Hand.
 */
public record PantryStockCorrectionRequest(
        @DecimalMin(value = "0.0", message = "Der Bestand darf nicht negativ sein.")
        BigDecimal amount) {
}
