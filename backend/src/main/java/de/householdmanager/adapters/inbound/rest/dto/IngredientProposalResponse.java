package de.householdmanager.adapters.inbound.rest.dto;

import de.householdmanager.application.port.in.RecipeUseCase.IngredientProposalView;
import de.householdmanager.domain.model.RecipeCategory;
import java.math.BigDecimal;

/**
 * Ausgehendes DTO: eine vom Modell vorgeschlagene Zutat (AC2).
 *
 * <p>Menge, Preis und Abteilung sind optional, weil die Quelle sie nicht
 * immer nennt.
 */
public record IngredientProposalResponse(
        String name,
        BigDecimal amount,
        String unit,
        String note,
        BigDecimal price,
        RecipeCategory category) {

    public static IngredientProposalResponse from(IngredientProposalView view) {
        return new IngredientProposalResponse(view.name(), view.amount(), view.unit(),
                view.note(), view.price(), view.category());
    }
}
