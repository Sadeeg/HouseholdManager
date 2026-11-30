package de.householdmanager.adapters.inbound.rest.dto;

import de.householdmanager.application.port.in.RecipeUseCase.RecipeSummaryView;
import de.householdmanager.domain.model.RecipeCategory;
import java.math.BigDecimal;
import java.util.List;

/**
 * Ausgehendes DTO: ein Rezept in der Listenansicht (ohne Zutaten).
 */
public record RecipeSummaryResponse(
        Long id,
        String title,
        String sourceUrl,
        int baseServings,
        int activeMinutes,
        int totalMinutes,
        List<RecipeCategory> categories,
        BigDecimal totalPrice) {

    public static RecipeSummaryResponse from(RecipeSummaryView view) {
        return new RecipeSummaryResponse(view.id(), view.title(), view.sourceUrl(), view.baseServings(),
                view.activeMinutes(), view.totalMinutes(), view.categories(), view.totalPrice());
    }
}
