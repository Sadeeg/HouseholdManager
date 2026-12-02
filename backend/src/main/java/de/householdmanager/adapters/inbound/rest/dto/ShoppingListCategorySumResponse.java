package de.householdmanager.adapters.inbound.rest.dto;

import de.householdmanager.application.port.in.ShoppingListUseCase.CategorySumView;
import de.householdmanager.domain.model.RecipeCategory;
import java.math.BigDecimal;

/**
 * Ausgehendes DTO: die Summe einer Abteilung der Einkaufsliste (AC39).
 */
public record ShoppingListCategorySumResponse(
        RecipeCategory category,
        BigDecimal sum) {

    public static ShoppingListCategorySumResponse from(CategorySumView view) {
        return new ShoppingListCategorySumResponse(view.category(), view.sum());
    }
}
