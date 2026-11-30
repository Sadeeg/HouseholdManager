package de.householdmanager.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.householdmanager.application.port.in.HouseholdRuleUseCase.RuleCommand;
import de.householdmanager.application.port.in.MembershipUseCase;
import de.householdmanager.domain.model.HouseholdRule;
import de.householdmanager.domain.model.MembershipRequiredException;
import de.householdmanager.domain.model.RuleType;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Test des Use Cases gegen den ausgehenden Port — ohne Spring, ohne
 * Datenbank.
 *
 * <p>Belegt: AC11 (je Regelart ein Wert, Ausschluss mit mehreren Zutaten)
 * und AC12 (eine Regelart ohne Wert wirkt nicht und wird nicht gespeichert).
 */
class HouseholdRuleUseCaseImplTest {

    private static final long HOUSEHOLD = 1L;
    private static final String MEMBER = "alice";

    private InMemoryHouseholdRuleRepository rules;
    private HouseholdRuleUseCaseImpl useCase;

    @BeforeEach
    void setUp() {
        rules = new InMemoryHouseholdRuleRepository();
        useCase = new HouseholdRuleUseCaseImpl(rules, new StubMembership(MEMBER));
    }

    // --- Werte je Regelart (AC11) --------------------------------------------------------

    @Test
    void updateRules_storesAValueForEveryRuleType() {
        useCase.updateRules(MEMBER, HOUSEHOLD, List.of(
                new RuleCommand("MAX_MEAT_DAYS", new BigDecimal("2"), null, List.of()),
                new RuleCommand("MAX_ACTIVE_MINUTES", new BigDecimal("45"), null, List.of()),
                new RuleCommand("MAX_BUDGET", new BigDecimal("120.00"), null, List.of()),
                new RuleCommand("REPEAT_DISTANCE", new BigDecimal("3"), null, List.of()),
                new RuleCommand("MIN_FISH_DAYS", new BigDecimal("1"), null, List.of()),
                new RuleCommand("MIN_VEGETARIAN_DAYS", new BigDecimal("2"), null, List.of())));

        assertThat(rules.stored).hasSize(6);
        assertThat(rules.stored).extracting(HouseholdRule::ruleType)
                .containsExactlyInAnyOrder(RuleType.MAX_MEAT_DAYS, RuleType.MAX_ACTIVE_MINUTES,
                        RuleType.MAX_BUDGET, RuleType.REPEAT_DISTANCE, RuleType.MIN_FISH_DAYS,
                        RuleType.MIN_VEGETARIAN_DAYS);
        assertThat(rules.stored).filteredOn(rule -> rule.ruleType() == RuleType.MAX_BUDGET)
                .allSatisfy(rule -> assertThat(rule.numericValue()).isEqualByComparingTo("120.00"));
    }

    @Test
    void updateRules_storesTheExclusionsOfTheExclusionRule() {
        useCase.updateRules(MEMBER, HOUSEHOLD, List.of(
                new RuleCommand("EXCLUDE_INGREDIENT", null, null, List.of("Pilze", "Oliven"))));

        assertThat(rules.stored).hasSize(1);
        HouseholdRule rule = rules.stored.get(0);
        assertThat(rule.ruleType()).isEqualTo(RuleType.EXCLUDE_INGREDIENT);
        assertThat(rule.exclusions()).containsExactly("Pilze", "Oliven");
    }

    @Test
    void listRules_returnsAnEntryForEveryRuleType() {
        var views = useCase.listRules(MEMBER, HOUSEHOLD);

        assertThat(views).hasSize(RuleType.values().length);
        assertThat(views).extracting(view -> view.ruleType())
                .containsExactly("EXCLUDE_INGREDIENT", "MAX_MEAT_DAYS", "MAX_ACTIVE_MINUTES",
                        "MAX_BUDGET", "REPEAT_DISTANCE", "MIN_FISH_DAYS", "MIN_VEGETARIAN_DAYS");
    }

    // --- Regelart ohne Wert (AC12) -------------------------------------------------------

    @Test
    void updateRules_aRuleTypeWithoutValue_isNotStored() {
        useCase.updateRules(MEMBER, HOUSEHOLD, List.of(
                new RuleCommand("MAX_MEAT_DAYS", new BigDecimal("2"), null, List.of()),
                new RuleCommand("MAX_BUDGET", null, null, List.of()),
                new RuleCommand("MIN_FISH_DAYS", null, "  ", List.of())));

        // Ohne Wert wirkt die Regel nicht — sie wird nicht gespeichert.
        assertThat(rules.stored).extracting(HouseholdRule::ruleType)
                .containsExactly(RuleType.MAX_MEAT_DAYS);
    }

    @Test
    void listRules_aRuleTypeWithoutValue_carriesNoValue() {
        useCase.updateRules(MEMBER, HOUSEHOLD, List.of(
                new RuleCommand("MAX_MEAT_DAYS", new BigDecimal("2"), null, List.of())));

        var views = useCase.listRules(MEMBER, HOUSEHOLD);

        assertThat(views).filteredOn(view -> view.ruleType().equals("MAX_MEAT_DAYS"))
                .singleElement()
                .satisfies(view -> assertThat(view.numericValue()).isEqualByComparingTo("2"));
        assertThat(views).filteredOn(view -> view.ruleType().equals("MAX_BUDGET"))
                .singleElement()
                .satisfies(view -> {
                    assertThat(view.numericValue()).isNull();
                    assertThat(view.exclusions()).isEmpty();
                });
    }

    @Test
    void updateRules_replacesTheRulesOfTheHousehold() {
        useCase.updateRules(MEMBER, HOUSEHOLD, List.of(
                new RuleCommand("MAX_MEAT_DAYS", new BigDecimal("2"), null, List.of())));
        useCase.updateRules(MEMBER, HOUSEHOLD, List.of(
                new RuleCommand("MIN_FISH_DAYS", new BigDecimal("1"), null, List.of())));

        assertThat(rules.stored).extracting(HouseholdRule::ruleType)
                .containsExactly(RuleType.MIN_FISH_DAYS);
    }

    @Test
    void updateRules_withUnknownRuleType_isRejected() {
        assertThatThrownBy(() -> useCase.updateRules(MEMBER, HOUSEHOLD, List.of(
                new RuleCommand("MAX_PIZZA_DAYS", new BigDecimal("2"), null, List.of()))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void listRules_byNonMember_isRejected() {
        assertThatThrownBy(() -> useCase.listRules("zoe", HOUSEHOLD))
                .isInstanceOf(MembershipRequiredException.class);
    }

    /** Die Regeln im Speicher. */
    static final class InMemoryHouseholdRuleRepository implements
            de.householdmanager.application.port.out.HouseholdRuleRepository {

        private final List<HouseholdRule> stored = new ArrayList<>();

        @Override
        public List<HouseholdRule> findByHousehold(long householdId) {
            return List.copyOf(stored);
        }

        @Override
        public void replace(long householdId, List<HouseholdRule> rules) {
            stored.clear();
            stored.addAll(rules);
        }
    }

    /** Die Mitgliedschaft: nur die genannten Personen sind Mitglieder. */
    static final class StubMembership implements MembershipUseCase {

        private final Set<String> members = new HashSet<>();

        StubMembership(String... members) {
            this.members.addAll(List.of(members));
        }

        @Override
        public List<MemberView> listMembers(String currentUserId, long householdId) {
            return List.of();
        }

        @Override
        public Optional<String> displayNameOf(String userId) {
            return Optional.empty();
        }

        @Override
        public MemberView addMember(String currentUserId, long householdId, String userId) {
            members.add(userId);
            return new MemberView(userId, userId, false);
        }

        @Override
        public void removeMember(String currentUserId, long householdId, String userId) {
            members.remove(userId);
        }

        @Override
        public void requireMembership(long householdId, String userId) {
            if (!members.contains(userId)) {
                throw new MembershipRequiredException("kein Mitglied");
            }
        }

        @Override
        public boolean isMember(long householdId, String userId) {
            return members.contains(userId);
        }
    }
}
