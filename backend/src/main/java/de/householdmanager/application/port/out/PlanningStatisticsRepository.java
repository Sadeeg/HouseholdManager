package de.householdmanager.application.port.out;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Ausgehender Port: die Rohdaten der Auswertung.
 *
 * <p>Die Auswertung braucht zwei Fakten: die abgeschlossenen Planperioden
 * mit ihren Werten und die Zahl der verworfenen Entwürfe je Periode. Beides
 * steht in den Entwürfen — freigegebene tragen die Werte der Periode,
 * verworfene zählen als verworfene Entwürfe. Ein eigener Port statt einer
 * Erweiterung der Entwurfsablage, weil die Auswertung eine eigene Frage
 * stellt und nicht den Entwurf bearbeitet.
 *
 * <p>Implementierung:
 * {@code adapters.outbound.persistence.PlanningStatisticsRepositoryAdapter}.
 */
public interface PlanningStatisticsRepository {

    /** Eine abgeschlossene Planperiode mit ihren Werten. */
    record CompletedPeriod(LocalDate periodStart, LocalDate periodEnd, BigDecimal planValue,
                           BigDecimal netValue) {
    }

    /** Die abgeschlossenen Planperioden des Haushalts (der Periode endet vor {@code today}). */
    List<CompletedPeriod> findCompletedPeriods(long householdId, LocalDate today);

    /** Die Zahl der verworfenen Entwürfe der Periode. */
    long countDiscardedDrafts(long householdId, LocalDate periodStart, LocalDate periodEnd);
}
