package de.householdmanager.adapters.inbound.rest.dto;

import de.householdmanager.application.port.in.ShoppingListUseCase.ItemCommand;
import java.math.BigDecimal;
import jakarta.validation.constraints.DecimalMin;
import java.math.BigDecimal;
import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;
import jakarta.validation.constraints.Size;

/**
 * Eingehendes DTO: ein eigener Einkaufsartikel (AC41).
 *
 * <p>Ohne Bezeichnung wird der Artikel abgelehnt und benannt (AC46).
 */
public record ShoppingListItemRequest(
        @NotBlank(message = "Eine Bezeichnung ist erforderlich.")
        @Size(max = 200, message = "Die Bezeichnung ist zu lang.")
        String name,
        @DecimalMin(value = "0.0", message = "Die Menge darf nicht negativ sein.")
        BigDecimal amount,
        @Size(max = 50, message = "Die Einheit ist zu lang.")
        String unit,
        @DecimalMin(value = "0.0", message = "Der Preis darf nicht negativ sein.")
        BigDecimal price,
        String category) {

    /** Der Auftrag an den Use Case. */
    public ItemCommand toCommand() {
        return new ItemCommand(name, amount, unit, price,
                category == null || category.isBlank() ? null : de.householdmanager.domain.model.RecipeCategory.valueOf(
                        category.trim().toUpperCase(java.util.Locale.ROOT)));
    }
}
