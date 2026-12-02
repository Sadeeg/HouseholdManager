package de.householdmanager.adapters.outbound.persistence;

import de.householdmanager.application.port.out.PlanningStatisticsRepository;
import de.householdmanager.domain.model.DraftStatus;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/**
 * Ausgehender Adapter: setzt den ausgehenden Port
 * {@link PlanningStatisticsRepository} auf JPA um.
 *
 * <p>Die Auswertung liest die Entwürfe: ein freigegebener Entwurf trägt die
 * Werte seiner Planperiode, ein verworfener zählt als verworfener Entwurf.
 */
@Repository
@RequiredArgsConstructor
public class PlanningStatisticsRepositoryAdapter implements PlanningStatisticsRepository {

    private final MealPlanDraftJpaRepository mealPlanDraftJpaRepository;

    @Override
    public List<CompletedPeriod> findCompletedPeriods(long householdId, LocalDate today) {
        List<CompletedPeriod> periods = new ArrayList<>();
        for (MealPlanDraftJpaEntity draft : mealPlanDraftJpaRepository
                .findAllByHouseholdIdAndStatusOrderByIdAsc(householdId, DraftStatus.RELEASED)) {
            if (draft.getPeriodEnd() == null || !draft.getPeriodEnd().isBefore(today)) {
                continue;
            }
            periods.add(new CompletedPeriod(draft.getPeriodStart(), draft.getPeriodEnd(),
                    draft.getPlanValue(), draft.getNetValue()));
        }
        return periods;
    }

    @Override
    public long countDiscardedDrafts(long householdId, LocalDate periodStart, LocalDate periodEnd) {
        return mealPlanDraftJpaRepository
                .findAllByHouseholdIdAndStatusOrderByIdAsc(householdId, DraftStatus.DISCARDED).stream()
                .filter(draft -> draft.getPeriodStart() != null
                        && !draft.getPeriodStart().isBefore(periodStart)
                        && !draft.getPeriodStart().isAfter(periodEnd))
                .count();
    }
}
