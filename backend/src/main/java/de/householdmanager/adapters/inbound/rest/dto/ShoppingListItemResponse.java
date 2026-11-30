package de.householdmanager.adapters.inbound.rest.dto;

import de.householdmanager.application.port.in.ShoppingListUseCase.ShoppingListItemView;
import de.householdmanager.domain.model.RecipeCategory;
import java.math.BigDecimal;

/**
 * Ausgehendes DTO: ein Artikel der Einkaufsliste.
 *
 * <p>Eigene Artikel tragen ihre Kennung ({@code id}); abgeleitete Artikel
 * tragen stattdessen den Planabend und die Zutat.
 */
public record ShoppingListItemResponse(
        Long id,
        String name,
        BigDecimal amount,
        String unit,
        BigDecimal price,
        RecipeCategory category,
        boolean checked,
        boolean own,
        Long planEntryId,
        Long ingredientId) {

    public static ShoppingListItemResponse from(ShoppingListItemView view) {
        return new ShoppingListItemResponse(view.id(), view.name(), view.amount(), view.unit(), view.price(),
                view.category(), view.checked(), view.own(), view.planEntryId(), view.ingredientId());
    }
}
