package de.householdmanager.adapters.inbound.rest.dto;

import de.householdmanager.application.port.in.ShoppingListUseCase.CategorySumView;
import de.householdmanager.application.port.in.ShoppingListUseCase.ShoppingListView;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Ausgehendes DTO: die Einkaufsliste mit Abteilungssummen und Gesamtsumme
 * (AC39).
 */
public record ShoppingListResponse(
        List<ShoppingListItemResponse> items,
        List<ShoppingListCategorySumResponse> categorySums,
        BigDecimal total,
        LocalDate periodStart) {

    public static ShoppingListResponse from(ShoppingListView view) {
        return new ShoppingListResponse(
                view.items().stream().map(ShoppingListItemResponse::from).toList(),
                view.categorySums().stream().map(ShoppingListCategorySumResponse::from).toList(),
                view.total(),
                view.periodStart());
    }
}
