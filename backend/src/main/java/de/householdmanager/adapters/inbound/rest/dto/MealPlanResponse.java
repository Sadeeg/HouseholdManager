package de.householdmanager.adapters.inbound.rest.dto;

import de.householdmanager.application.port.in.MealPlanUseCase.PlanEntryView;
import de.householdmanager.application.port.in.MealPlanUseCase.PlanView;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Ausgehendes DTO: der aktive Plan mit seinen sieben Abenden.
 */
public record MealPlanResponse(
        Long id,
        LocalDate periodStart,
        LocalDate periodEnd,
        BigDecimal planValue,
        LocalDate nextDraftDate,
        List<MealPlanEntryResponse> entries) {

    public static MealPlanResponse from(PlanView view) {
        return new MealPlanResponse(view.id(), view.periodStart(), view.periodEnd(), view.planValue(),
                view.nextDraftDate(), view.entries().stream().map(MealPlanEntryResponse::from).toList());
    }
}
