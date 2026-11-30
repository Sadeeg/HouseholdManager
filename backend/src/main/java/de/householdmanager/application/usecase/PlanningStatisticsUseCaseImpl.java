package de.householdmanager.application.usecase;

import de.householdmanager.application.port.in.MembershipUseCase;
import de.householdmanager.application.port.in.PlanningStatisticsUseCase;
import de.householdmanager.application.port.out.HouseholdRuleRepository;
import de.householdmanager.application.port.out.PlanningStatisticsRepository;
import de.householdmanager.domain.model.HouseholdRule;
import de.householdmanager.domain.model.RuleType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use Case „Auswertung" — die Werte der abgeschlossenen Planperioden.
 *
 * <p>Je abgeschlossener Periode: die Budget-Auslastung (der Planwert am
 * Wochenbudget), das Einkaufsvolumen (der Nettowert nach Vorratsabzug) und
 * die Zahl der verworfenen Entwürfe (AC50).
 */
@Service
@RequiredArgsConstructor
public class PlanningStatisticsUseCaseImpl implements PlanningStatisticsUseCase {

    private final PlanningStatisticsRepository planningStatisticsRepository;
    private final HouseholdRuleRepository householdRuleRepository;
    private final MembershipUseCase membershipUseCase;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<StatisticsView> statistics(String userId, long householdId) {
        membershipUseCase.requireMembership(householdId, userId);
        BigDecimal budget = householdRuleRepository.findByHousehold(householdId).stream()
                .filter(rule -> rule.ruleType() == RuleType.MAX_BUDGET && rule.hasValue())
                .map(HouseholdRule::numericValue)
                .findFirst()
                .orElse(null);
        return planningStatisticsRepository.findCompletedPeriods(householdId, LocalDate.now(clock)).stream()
                .map(period -> {
                    BigDecimal usage = budget == null || budget.signum() == 0
                            ? null
                            : period.planValue().divide(budget, 4, RoundingMode.HALF_UP);
                    long discarded = planningStatisticsRepository.countDiscardedDrafts(householdId,
                            period.periodStart(), period.periodEnd());
                    return new StatisticsView(period.periodStart(), period.periodEnd(), period.planValue(),
                            budget, usage, period.netValue(), discarded);
                })
                .toList();
    }
}
