package de.householdmanager.adapters.inbound.rest.dto;

import de.householdmanager.application.port.in.PlanningStatisticsUseCase.StatisticsView;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Ausgehendes DTO: die Werte einer abgeschlossenen Planperiode (AC50).
 */
public record PlanningStatisticsResponse(
        LocalDate periodStart,
        LocalDate periodEnd,
        BigDecimal planValue,
        BigDecimal budget,
        BigDecimal budgetUsage,
        BigDecimal purchaseVolume,
        long discardedDrafts) {

    public static PlanningStatisticsResponse from(StatisticsView view) {
        return new PlanningStatisticsResponse(view.periodStart(), view.periodEnd(), view.planValue(),
                view.budget(), view.budgetUsage(), view.purchaseVolume(), view.discardedDrafts());
    }
}
