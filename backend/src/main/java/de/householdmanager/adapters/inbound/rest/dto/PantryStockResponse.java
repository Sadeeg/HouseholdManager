package de.householdmanager.adapters.inbound.rest.dto;

import de.householdmanager.application.port.in.PantryUseCase.PantryStockView;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Ausgehendes DTO: ein Bestandsartikel (AC47).
 */
public record PantryStockResponse(
        Long id,
        String name,
        BigDecimal amount,
        String unit,
        Instant updatedAt) {

    public static PantryStockResponse from(PantryStockView view) {
        return new PantryStockResponse(view.id(), view.name(), view.amount(), view.unit(), view.updatedAt());
    }
}
