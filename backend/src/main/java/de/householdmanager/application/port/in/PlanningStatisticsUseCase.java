package de.householdmanager.application.port.in;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Eingehender Port: die Auswertung über abgeschlossene Planperioden
 * (Issue #38, Phase 2).
 *
 * <p>Je abgeschlossener Periode: Budget-Auslastung, Einkaufsvolumen und die
 * Zahl der verworfenen Entwürfe (AC50).
 *
 * <p>Implementierung:
 * {@code application.usecase.PlanningStatisticsUseCaseImpl}.
 */
public interface PlanningStatisticsUseCase {

    /** Die Werte einer abgeschlossenen Planperiode. */
    record StatisticsView(LocalDate periodStart, LocalDate periodEnd, BigDecimal planValue, BigDecimal budget,
                          BigDecimal budgetUsage, BigDecimal purchaseVolume, long discardedDrafts) {
    }

    /** Die Auswertung des Haushalts — je abgeschlossener Planperiode ein Eintrag. */
    List<StatisticsView> statistics(String userId, long householdId);
}
