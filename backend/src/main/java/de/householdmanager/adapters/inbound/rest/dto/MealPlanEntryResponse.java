package de.householdmanager.adapters.inbound.rest.dto;

import de.householdmanager.application.port.in.MealPlanUseCase.PlanEntryView;
import java.time.LocalDate;

/**
 * Ausgehendes DTO: ein Abend im aktiven Plan.
 */
public record MealPlanEntryResponse(
        Long id,
        LocalDate planDate,
        Long recipeId,
        String title,
        int servings,
        int activeMinutes,
        boolean skipped) {

    public static MealPlanEntryResponse from(PlanEntryView view) {
        return new MealPlanEntryResponse(view.id(), view.planDate(), view.recipeId(), view.title(),
                view.servings(), view.activeMinutes(), view.skipped());
    }
}
