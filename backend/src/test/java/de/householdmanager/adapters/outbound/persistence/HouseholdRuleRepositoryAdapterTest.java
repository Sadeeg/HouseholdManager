package de.householdmanager.adapters.outbound.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import de.householdmanager.domain.model.HouseholdRule;
import de.householdmanager.domain.model.RuleType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Test des ausgehenden Regel-Adapters gegen eine echte PostgreSQL-Instanz
 * (Testcontainers).
 *
 * <p>Belegt das Ersetzen der Regeln (die Ausschlüsse hängen per CASCADE an
 * ihrer Regel) und die Trennung der Haushalte (AC11).
 */
@DataJpaTest
@Import(HouseholdRuleRepositoryAdapter.class)
@ImportTestcontainers
class HouseholdRuleRepositoryAdapterTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private HouseholdRuleRepositoryAdapter adapter;

    @Autowired
    private HouseholdJpaRepository householdJpaRepository;

    private long householdA;
    private long householdB;

    @BeforeEach
    void giveHouseholds() {
        householdA = givenHousehold("Haushalt A");
        householdB = givenHousehold("Haushalt B");
    }

    @Test
    void replace_storesTheRuleWithItsValue() {
        adapter.replace(householdA, List.of(
                new HouseholdRule(null, householdA, RuleType.MAX_MEAT_DAYS,
                        new BigDecimal("2"), null, List.of())));

        List<HouseholdRule> rules = adapter.findByHousehold(householdA);
        assertThat(rules).hasSize(1);
        assertThat(rules.get(0).ruleType()).isEqualTo(RuleType.MAX_MEAT_DAYS);
        assertThat(rules.get(0).numericValue()).isEqualByComparingTo("2");
        assertThat(rules.get(0).exclusions()).isEmpty();
    }

    @Test
    void replace_storesTheExclusionsOfTheExclusionRule() {
        adapter.replace(householdA, List.of(
                new HouseholdRule(null, householdA, RuleType.EXCLUDE_INGREDIENT,
                        null, null, List.of("Pilze", "Oliven"))));

        HouseholdRule rule = adapter.findByHousehold(householdA).get(0);
        assertThat(rule.ruleType()).isEqualTo(RuleType.EXCLUDE_INGREDIENT);
        assertThat(rule.exclusions()).containsExactly("Pilze", "Oliven");
    }

    @Test
    void replace_replacesTheRulesOfTheHousehold() {
        adapter.replace(householdA, List.of(
                new HouseholdRule(null, householdA, RuleType.MAX_MEAT_DAYS,
                        new BigDecimal("2"), null, List.of())));
        adapter.replace(householdA, List.of(
                new HouseholdRule(null, householdA, RuleType.MIN_FISH_DAYS,
                        new BigDecimal("1"), null, List.of())));

        List<HouseholdRule> rules = adapter.findByHousehold(householdA);
        assertThat(rules).hasSize(1);
        assertThat(rules.get(0).ruleType()).isEqualTo(RuleType.MIN_FISH_DAYS);
    }

    @Test
    void replace_removesTheExclusionsOfTheReplacedRule() {
        adapter.replace(householdA, List.of(
                new HouseholdRule(null, householdA, RuleType.EXCLUDE_INGREDIENT,
                        null, null, List.of("Pilze", "Oliven"))));
        adapter.replace(householdA, List.of(
                new HouseholdRule(null, householdA, RuleType.EXCLUDE_INGREDIENT,
                        null, null, List.of("Pilze"))));

        HouseholdRule rule = adapter.findByHousehold(householdA).get(0);
        assertThat(rule.exclusions()).containsExactly("Pilze");
    }

    @Test
    void findByHousehold_isScopedToTheHousehold() {
        adapter.replace(householdA, List.of(
                new HouseholdRule(null, householdA, RuleType.MAX_MEAT_DAYS,
                        new BigDecimal("2"), null, List.of())));

        assertThat(adapter.findByHousehold(householdB)).isEmpty();
    }

    private long givenHousehold(String name) {
        return householdJpaRepository.save(HouseholdJpaEntity.builder()
                .name(name)
                .createdAt(Instant.parse("2026-01-01T00:00:00Z"))
                .createdBy("alice")
                .build()).getId();
    }
}
