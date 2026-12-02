package de.householdmanager.adapters.inbound.rest.dto;

import de.householdmanager.application.port.in.PantryUseCase.StockCommand;
import java.math.BigDecimal;
import jakarta.validation.constraints.DecimalMin;
import java.math.BigDecimal;
import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;
import jakarta.validation.constraints.Size;

/**
 * Eingehendes DTO: ein Bestandsartikel mit Menge (der „Zum Vorrat
 * hinzufügen"-Dialog).
 */
public record PantryStockRequest(
        @NotBlank(message = "Eine Bezeichnung ist erforderlich.")
        @Size(max = 200, message = "Die Bezeichnung ist zu lang.")
        String name,
        @DecimalMin(value = "0.0", message = "Die Menge darf nicht negativ sein.")
        BigDecimal amount,
        @Size(max = 50, message = "Die Einheit ist zu lang.")
        String unit) {

    /** Der Auftrag an den Use Case. */
    public StockCommand toCommand() {
        return new StockCommand(name, amount, unit);
    }
}
