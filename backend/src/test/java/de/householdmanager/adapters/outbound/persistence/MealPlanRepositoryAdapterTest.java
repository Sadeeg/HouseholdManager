package de.householdmanager.adapters.outbound.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.householdmanager.config.ClockConfig;
import de.householdmanager.domain.model.DraftStatus;
import de.householdmanager.domain.model.MealPlan;
import de.householdmanager.domain.model.MealPlanDraft;
import de.householdmanager.domain.model.MealPlanDraftEntry;
import de.householdmanager.domain.model.MealPlanDraftViolation;
import de.householdmanager.domain.model.MealPlanEntry;
import de.householdmanager.domain.model.PlanStatus;
import de.householdmanager.domain.model.RuleType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Test des ausgehenden Adapters gegen eine echte PostgreSQL-Instanz
 * (Testcontainers). Prüft das Mapping von Plan und Entwurf.
 */
@DataJpaTest
@Import({MealPlanRepositoryAdapter.class, MealPlanDraftRepositoryAdapter.class, ClockConfig.class})
@ImportTestcontainers
class MealPlanRepositoryAdapterTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private MealPlanRepositoryAdapter planAdapter;

    @Autowired
    private MealPlanDraftRepositoryAdapter draftAdapter;

    @Autowired
    private HouseholdJpaRepository householdJpaRepository;

    @Autowired
    private RecipeJpaRepository recipeJpaRepository;

    private long household;

    @BeforeEach
    void giveHousehold() {
        household = householdJpaRepository.save(HouseholdJpaEntity.builder()
                .name("Haushalt A")
                .createdAt(Instant.parse("2026-01-01T00:00:00Z"))
                .createdBy("alice")
                .build()).getId();
    }

    @Test
    void save_persistsThePlanWithItsEvenings() {
        MealPlan saved = planAdapter.save(plan(LocalDate.of(2026, 3, 2)));

        assertThat(saved.id()).isNotNull();
        MealPlan loaded = planAdapter.findActive(household).orElseThrow();
        assertThat(loaded.periodStart()).isEqualTo(LocalDate.of(2026, 3, 2));
        assertThat(loaded.periodEnd()).isEqualTo(LocalDate.of(2026, 3, 8));
        assertThat(loaded.entries()).hasSize(2);
        assertThat(loaded.entries().get(0).planDate()).isEqualTo(LocalDate.of(2026, 3, 2));
        assertThat(loaded.entries().get(0).servings()).isEqualTo(2);
    }

    @Test
    void endActive_endsThePlanAndAllowsTheSuccessor() {
        planAdapter.save(plan(LocalDate.of(2026, 3, 2)));

        planAdapter.endActive(household);

        assertThat(planAdapter.findActive(household)).isEmpty();
        // Genau ein aktiver Plan je Haushalt — der Nachfolger ist möglich.
        MealPlan successor = planAdapter.save(plan(LocalDate.of(2026, 3, 9)));
        assertThat(successor.id()).isNotNull();
        assertThat(planAdapter.findActive(household)).isPresent();
    }

    @Test
    void save_keepsTheIdentityOfTheEvenings() {
        MealPlan saved = planAdapter.save(plan(LocalDate.of(2026, 3, 2)));
        Long firstEntryId = saved.entries().get(0).id();

        MealPlan changed = new MealPlan(saved.id(), household, PlanStatus.ACTIVE, saved.periodStart(),
                saved.periodEnd(), List.of(
                        new MealPlanEntry(firstEntryId, household, saved.id(), LocalDate.of(2026, 3, 2), null, 0, 0),
                        new MealPlanEntry(saved.entries().get(1).id(), household, saved.id(),
                                LocalDate.of(2026, 3, 3), null, 2, 1)));
        planAdapter.save(changed);

        MealPlan loaded = planAdapter.findActive(household).orElseThrow();
        assertThat(loaded.entries().get(0).id()).isEqualTo(firstEntryId);
        assertThat(loaded.entries().get(0).recipeId()).isNull();
        assertThat(loaded.entries().get(0).servings()).isZero();
    }

    /**
     * Der ausgefallene Abend: die Gerichte der folgenden Abende rücken eine
     * Position nach vorn, der letzte Abend bleibt leer. Der Plan umfasst
     * weiterhin **sieben** Abende, und **kein Gericht geht verloren** (AC35,
     * AC36) — geprüft gegen die echte Datenbank, nicht gegen eine Attrappe.
     */
    @Test
    void save_afterASkip_keepsSevenEveningsAndLosesNoDish() {
        MealPlan saved = planAdapter.save(sevenEveningPlan(LocalDate.of(2026, 3, 2)));
        List<MealPlanEntry> entries = saved.entries();
        List<Long> recipeIds = entries.stream().map(MealPlanEntry::recipeId).toList();

        // Der ausgefallene Abend (Position 1) entfällt; die Gerichte der
        // folgenden Abende rücken nach vorn; der letzte Abend bleibt leer.
        // Jede Zeile behält ihre Kennung — die Zeile des ausgefallenen
        // Abends wandert auf den letzten Abend und trägt dort kein Gericht.
        int skippedPosition = 1;
        List<MealPlanEntry> shifted = new ArrayList<>();
        for (int position = 0; position < entries.size(); position++) {
            LocalDate date = saved.periodStart().plusDays(position);
            if (position < skippedPosition) {
                MealPlanEntry source = entries.get(position);
                shifted.add(new MealPlanEntry(source.id(), household, saved.id(), date, source.recipeId(),
                        source.servings(), position));
            } else if (position < entries.size() - 1) {
                MealPlanEntry moved = entries.get(position + 1);
                shifted.add(new MealPlanEntry(moved.id(), household, saved.id(), date, moved.recipeId(),
                        moved.servings(), position));
            } else {
                MealPlanEntry skipped = entries.get(skippedPosition);
                shifted.add(new MealPlanEntry(skipped.id(), household, saved.id(), date, null, 0, position));
            }
        }
        planAdapter.save(new MealPlan(saved.id(), household, PlanStatus.ACTIVE, saved.periodStart(),
                saved.periodEnd(), shifted));

        MealPlan loaded = planAdapter.findActive(household).orElseThrow();
        assertThat(loaded.entries()).hasSize(7);
        assertThat(loaded.entries()).filteredOn(entry -> entry.recipeId() == null).hasSize(1);
        assertThat(loaded.entries()).filteredOn(entry -> entry.recipeId() != null).hasSize(6);
        // Die Rezepte der übrigen Abende sind unverändert — kein Gericht geht verloren.
        assertThat(loaded.entries().stream().filter(entry -> entry.recipeId() != null)
                .map(MealPlanEntry::recipeId)).containsExactlyElementsOf(
                        recipeIds.stream().filter(id -> !id.equals(recipeIds.get(1))).toList());
        // Der gerettete Plan trägt die Gerichte in der verschobenen Reihenfolge.
        assertThat(loaded.entries().get(1).recipeId()).isEqualTo(recipeIds.get(2));
        assertThat(loaded.entries().get(5).recipeId()).isEqualTo(recipeIds.get(6));
        assertThat(loaded.entries().get(6).recipeId()).isNull();
    }

    @Test
    void save_rejectsDuplicatedEveningIds() {
        MealPlan saved = planAdapter.save(plan(LocalDate.of(2026, 3, 2)));
        Long firstEntryId = saved.entries().get(0).id();

        MealPlan duplicated = new MealPlan(saved.id(), household, PlanStatus.ACTIVE, saved.periodStart(),
                saved.periodEnd(), List.of(
                        new MealPlanEntry(firstEntryId, household, saved.id(), LocalDate.of(2026, 3, 2), null, 2, 0),
                        new MealPlanEntry(firstEntryId, household, saved.id(), LocalDate.of(2026, 3, 3), null, 2, 1)));

        assertThatThrownBy(() -> planAdapter.save(duplicated))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void twoActivePlansInOneHousehold_areRejectedByTheDatabase() {
        planAdapter.save(plan(LocalDate.of(2026, 3, 2)));

        assertThatThrownBy(() -> {
            planAdapter.save(plan(LocalDate.of(2026, 3, 9)));
            planAdapter.findActive(household);
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void saveDraft_persistsTheDraftWithItsEveningsAndViolations() {
        MealPlanDraft saved = draftAdapter.save(draft());

        assertThat(saved.id()).isNotNull();
        MealPlanDraft loaded = draftAdapter.findById(household, saved.id()).orElseThrow();
        assertThat(loaded.status()).isEqualTo(DraftStatus.OPEN);
        assertThat(loaded.periodStart()).isEqualTo(LocalDate.of(2026, 3, 9));
        assertThat(loaded.planValue()).isEqualByComparingTo("28.00");
        assertThat(loaded.netValue()).isEqualByComparingTo("24.00");
        assertThat(loaded.entries()).hasSize(1);
        assertThat(loaded.entries().get(0).proposedTitle()).isEqualTo("Kartoffelauflauf");
        assertThat(loaded.violations()).hasSize(1);
        assertThat(loaded.violations().get(0).ruleType()).isEqualTo(RuleType.MAX_MEAT_DAYS);
    }

    @Test
    void findOpen_returnsOnlyTheOpenDrafts() {
        MealPlanDraft open = draftAdapter.save(draft());
        MealPlanDraft released = draftAdapter.save(draft());
        draftAdapter.save(new MealPlanDraft(released.id(), household, DraftStatus.RELEASED,
                released.periodStart(), released.periodEnd(), released.planValue(), released.netValue(),
                released.entries(), released.violations()));

        assertThat(draftAdapter.findOpen(household)).extracting(draft -> draft.id()).containsExactly(open.id());
        assertThat(draftAdapter.findByHousehold(household)).hasSize(2);
        assertThat(draftAdapter.existsOpenWithPeriodStart(household, LocalDate.of(2026, 3, 9))).isTrue();
        assertThat(draftAdapter.existsOpenWithPeriodStart(household, LocalDate.of(2026, 4, 1))).isFalse();
    }

    private MealPlan plan(LocalDate periodStart) {
        List<MealPlanEntry> entries = List.of(
                new MealPlanEntry(null, household, 0L, periodStart, null, 2, 0),
                new MealPlanEntry(null, household, 0L, periodStart.plusDays(1), null, 2, 1));
        return new MealPlan(null, household, PlanStatus.ACTIVE, periodStart, periodStart.plusDays(6), entries);
    }

    /** Ein Plan mit sieben Abenden und je einem Gericht (sieben eigene Rezepte). */
    private MealPlan sevenEveningPlan(LocalDate periodStart) {
        List<MealPlanEntry> entries = new ArrayList<>();
        for (int position = 0; position < 7; position++) {
            Long recipeId = recipeJpaRepository.save(RecipeJpaEntity.builder()
                    .householdId(household)
                    .sourceUrl("https://example.org/gericht-" + position)
                    .title("Gericht " + position)
                    .baseServings(4)
                    .activeMinutes(30)
                    .totalMinutes(45)
                    .createdAt(Instant.parse("2026-01-01T00:00:00Z"))
                    .build()).getId();
            entries.add(new MealPlanEntry(null, household, 0L, periodStart.plusDays(position),
                    recipeId, 2, position));
        }
        return new MealPlan(null, household, PlanStatus.ACTIVE, periodStart, periodStart.plusDays(6), entries);
    }

    private MealPlanDraft draft() {
        List<MealPlanDraftEntry> entries = List.of(new MealPlanDraftEntry(null, household, 0L,
                LocalDate.of(2026, 3, 9), null, "Kartoffelauflauf", "https://example.org/auflauf", 2, 0));
        List<MealPlanDraftViolation> violations = List.of(new MealPlanDraftViolation(null, household, 0L,
                RuleType.MAX_MEAT_DAYS, "Der Plan enthält 1 Fleischabend(e), erlaubt sind 0."));
        return new MealPlanDraft(null, household, DraftStatus.OPEN, LocalDate.of(2026, 3, 9),
                LocalDate.of(2026, 3, 15), new BigDecimal("28.00"), new BigDecimal("24.00"), entries,
                violations);
    }
}
