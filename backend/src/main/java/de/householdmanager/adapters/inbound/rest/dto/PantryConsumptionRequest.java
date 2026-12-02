package de.householdmanager.adapters.inbound.rest.dto;

import java.math.BigDecimal;
import jakarta.validation.constraints.DecimalMin;

/**
 * Eingehendes DTO: eine Verbrauchsbuchung (AC48).
 */
public record PantryConsumptionRequest(
        @DecimalMin(value = "0.0", message = "Die Menge darf nicht negativ sein.")
        BigDecimal amount) {
}
