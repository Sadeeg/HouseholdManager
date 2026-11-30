package de.householdmanager.adapters.inbound.rest.dto;

import de.householdmanager.application.port.in.RecipeUseCase.IngredientView;
import de.householdmanager.domain.model.RecipeCategory;
import java.math.BigDecimal;

/**
 * Ausgehendes DTO: eine gespeicherte Zutat eines Rezepts.
 */
public record IngredientResponse(
        Long id,
        String name,
        BigDecimal amount,
        String unit,
        String note,
        BigDecimal price,
        RecipeCategory category,
        int position) {

    public static IngredientResponse from(IngredientView view) {
        return new IngredientResponse(view.id(), view.name(), view.amount(), view.unit(),
                view.note(), view.price(), view.category(), view.position());
    }
}
