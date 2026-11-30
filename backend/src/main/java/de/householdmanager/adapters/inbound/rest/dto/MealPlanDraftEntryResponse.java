package de.householdmanager.adapters.inbound.rest.dto;

import de.householdmanager.application.port.in.MealPlanUseCase.DraftEntryView;
import java.time.LocalDate;

/**
 * Ausgehendes DTO: ein Abend in einem Planentwurf.
 *
 * <p>{@code recipeMissing} kennzeichnet ein Gericht, dessen Rezept fehlt
 * (AC20).
 */
public record MealPlanDraftEntryResponse(
        Long id,
        LocalDate planDate,
        Long recipeId,
        String title,
        String sourceUrl,
        int servings,
        boolean recipeMissing,
        int activeMinutes) {

    public static MealPlanDraftEntryResponse from(DraftEntryView view) {
        return new MealPlanDraftEntryResponse(view.id(), view.planDate(), view.recipeId(), view.title(),
                view.sourceUrl(), view.servings(), view.recipeMissing(), view.activeMinutes());
    }
}
