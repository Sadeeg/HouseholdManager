package de.householdmanager.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import de.householdmanager.application.port.in.PlanningStatisticsUseCase.StatisticsView;
import de.householdmanager.application.port.out.PlanningStatisticsRepository;
import de.householdmanager.domain.model.HouseholdRule;
import de.householdmanager.domain.model.RuleType;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Test des Use Cases gegen ausgehende Ports — ohne Spring, ohne Datenbank.
 *
 * <p>Belegt: AC50 (je abgeschlossener Planperiode Budget-Auslastung,
 * Einkaufsvolumen und Zahl der verworfenen Entwürfe).
 */
class PlanningStatisticsUseCaseImplTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:15:30Z");
    private static final long HOUSEHOLD = 1L;
    private static final String MEMBER = "alice";

    private PlanningFakes.Rules rules;
    private FakeStatistics statistics;
    private PlanningStatisticsUseCaseImpl useCase;

    @BeforeEach
    void setUp() {
        rules = new PlanningFakes.Rules();
        statistics = new FakeStatistics();
        useCase = new PlanningStatisticsUseCaseImpl(statistics, rules, new PlanningFakes.Members(MEMBER),
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
    }

    @Test
    void statistics_reportsBudgetUsagePurchaseVolumeAndDiscardedDrafts() {
        statistics.periods.add(new PlanningStatisticsRepository.CompletedPeriod(
                LocalDate.of(2025, 12, 8), LocalDate.of(2025, 12, 14), new BigDecimal("80.00"),
                new BigDecimal("64.00")));
        statistics.discarded = 2;
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.MAX_BUDGET, new BigDecimal("100.00"), null,
                List.of()));

        List<StatisticsView> views = useCase.statistics(MEMBER, HOUSEHOLD);

        assertThat(views).hasSize(1);
        StatisticsView view = views.get(0);
        assertThat(view.planValue()).isEqualByComparingTo("80.00");
        assertThat(view.budget()).isEqualByComparingTo("100.00");
        assertThat(view.budgetUsage()).isEqualByComparingTo("0.8000");
        assertThat(view.purchaseVolume()).isEqualByComparingTo("64.00");
        assertThat(view.discardedDrafts()).isEqualTo(2);
    }

    @Test
    void statistics_withoutBudget_reportsNoUsage() {
        statistics.periods.add(new PlanningStatisticsRepository.CompletedPeriod(
                LocalDate.of(2025, 12, 8), LocalDate.of(2025, 12, 14), new BigDecimal("80.00"),
                new BigDecimal("64.00")));

        List<StatisticsView> views = useCase.statistics(MEMBER, HOUSEHOLD);

        assertThat(views.get(0).budget()).isNull();
        assertThat(views.get(0).budgetUsage()).isNull();
        assertThat(views.get(0).purchaseVolume()).isEqualByComparingTo("64.00");
    }

    @Test
    void statistics_withoutCompletedPeriod_isEmpty() {
        assertThat(useCase.statistics(MEMBER, HOUSEHOLD)).isEmpty();
    }

    /** Der Auswertungsport im Speicher. */
    static final class FakeStatistics implements PlanningStatisticsRepository {

        private final List<CompletedPeriod> periods = new java.util.ArrayList<>();
        private long discarded;

        @Override
        public List<CompletedPeriod> findCompletedPeriods(long householdId, LocalDate today) {
            return List.copyOf(periods);
        }

        @Override
        public long countDiscardedDrafts(long householdId, LocalDate periodStart, LocalDate periodEnd) {
            return discarded;
        }
    }
}
