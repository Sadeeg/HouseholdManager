package de.householdmanager.adapters.inbound.rest.dto;

import de.householdmanager.application.port.in.MealPlanUseCase.DraftView;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Ausgehendes DTO: ein Planentwurf mit seinen Werten und Verstößen (AC26).
 */
public record MealPlanDraftResponse(
        Long id,
        String status,
        LocalDate periodStart,
        LocalDate periodEnd,
        BigDecimal planValue,
        BigDecimal netValue,
        int meatDays,
        int fishDays,
        int vegetarianDays,
        List<MealPlanDraftEntryResponse> entries,
        List<MealPlanDraftViolationResponse> violations) {

    public static MealPlanDraftResponse from(DraftView view) {
        return new MealPlanDraftResponse(view.id(), view.status(), view.periodStart(), view.periodEnd(),
                view.planValue(), view.netValue(), view.meatDays(), view.fishDays(), view.vegetarianDays(),
                view.entries().stream().map(MealPlanDraftEntryResponse::from).toList(),
                view.violations().stream().map(MealPlanDraftViolationResponse::from).toList());
    }
}
