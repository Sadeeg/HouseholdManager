package de.householdmanager.adapters.outbound.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.householdmanager.config.ClockConfig;
import de.householdmanager.domain.model.RecipeCategory;
import de.householdmanager.domain.model.ShoppingListItem;
import de.householdmanager.domain.model.ShoppingListState;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Test des ausgehenden Adapters gegen eine echte PostgreSQL-Instanz
 * (Testcontainers). Prüft das Mapping von eigenen Artikeln und Abhakkennzeichen.
 */
@DataJpaTest
@Import({ShoppingListRepositoryAdapter.class, ClockConfig.class})
@ImportTestcontainers
class ShoppingListRepositoryAdapterTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private ShoppingListRepositoryAdapter adapter;

    @Autowired
    private HouseholdJpaRepository householdJpaRepository;

    @Autowired
    private JdbcTemplate jdbc;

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
    void addOwnItem_persistsTheOwnItem() {
        ShoppingListItem saved = adapter.addOwnItem(household, new ShoppingListItem(null, household,
                "Geburtstagskerzen", new BigDecimal("1"), "St", new BigDecimal("3.00"),
                RecipeCategory.GROCERIES, false, null, Instant.parse("2026-03-01T09:00:00Z")));

        assertThat(saved.id()).isNotNull();
        ShoppingListItem loaded = adapter.findOwnItems(household).get(0);
        assertThat(loaded.name()).isEqualTo("Geburtstagskerzen");
        assertThat(loaded.amount()).isEqualByComparingTo("1");
        assertThat(loaded.price()).isEqualByComparingTo("3.00");
        assertThat(loaded.category()).isEqualTo(RecipeCategory.GROCERIES);
    }

    @Test
    void deleteOwnItem_removesTheItem() {
        ShoppingListItem saved = adapter.addOwnItem(household, new ShoppingListItem(null, household,
                "Geburtstagskerzen", new BigDecimal("1"), "St", new BigDecimal("3.00"),
                RecipeCategory.GROCERIES, false, null, Instant.parse("2026-03-01T09:00:00Z")));

        adapter.deleteOwnItem(household, saved.id());

        assertThat(adapter.findOwnItems(household)).isEmpty();
    }

    @Test
    void markOwnItemChecked_storesTheCheck() {
        ShoppingListItem saved = adapter.addOwnItem(household, new ShoppingListItem(null, household,
                "Geburtstagskerzen", new BigDecimal("1"), "St", null, null, false, null,
                Instant.parse("2026-03-01T09:00:00Z")));

        adapter.markOwnItemChecked(household, saved.id(), true, Instant.parse("2026-03-02T10:00:00Z"));

        ShoppingListItem loaded = adapter.findOwnItems(household).get(0);
        assertThat(loaded.checked()).isTrue();
        assertThat(loaded.checkedAt()).isEqualTo(Instant.parse("2026-03-02T10:00:00Z"));
    }

    @Test
    void saveState_storesTheCheckOfADerivedItem() {
        PlanEvening evening = givenAPlanEntry();

        ShoppingListState saved = adapter.saveState(new ShoppingListState(null, household,
                LocalDate.of(2026, 3, 2), evening.entryId(), evening.ingredientId(), new BigDecimal("1.5"),
                Instant.parse("2026-03-02T10:00:00Z")));

        assertThat(saved.id()).isNotNull();
        List<ShoppingListState> states = adapter.findStates(household, LocalDate.of(2026, 3, 2));
        assertThat(states).hasSize(1);
        assertThat(states.get(0).planEntryId()).isEqualTo(evening.entryId());
        assertThat(states.get(0).boughtAmount()).isEqualByComparingTo("1.5");
        // Der Zustand gehört zur Planperiode.
        assertThat(adapter.findStates(household, LocalDate.of(2026, 3, 9))).isEmpty();
    }

    @Test
    void twoStatesForTheSameEveningAndIngredient_areRejectedByTheDatabase() {
        PlanEvening evening = givenAPlanEntry();
        adapter.saveState(new ShoppingListState(null, household, LocalDate.of(2026, 3, 2), evening.entryId(),
                evening.ingredientId(), new BigDecimal("1.5"), Instant.parse("2026-03-02T10:00:00Z")));

        assertThatThrownBy(() -> {
            adapter.saveState(new ShoppingListState(null, household, LocalDate.of(2026, 3, 2),
                    evening.entryId(), evening.ingredientId(), new BigDecimal("1.5"),
                    Instant.parse("2026-03-02T11:00:00Z")));
            adapter.findStates(household, LocalDate.of(2026, 3, 2));
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    /** Ein Planabend mit einer Zutat — der Zustand hängt daran. */
    private PlanEvening givenAPlanEntry() {
        Long planId = jdbc.queryForObject(
                "INSERT INTO meal_plan (household_id, status, period_start, period_end, created_at) "
                        + "VALUES (?, 'ACTIVE', DATE '2026-03-02', DATE '2026-03-08', now()) RETURNING id",
                Long.class, household);
        Long entryId = jdbc.queryForObject(
                "INSERT INTO meal_plan_entry (household_id, meal_plan_id, plan_date, servings, position, "
                        + "created_at) VALUES (?, ?, DATE '2026-03-02', 2, 0, now()) RETURNING id",
                Long.class, household, planId);
        jdbc.update("INSERT INTO recipe (household_id, source_url, title, base_servings, active_minutes, "
                + "total_minutes, created_at) "
                + "VALUES (?, 'https://example.org/auflauf', 'Kartoffelauflauf', 4, 30, 75, now())",
                household);
        Long recipeId = jdbc.queryForObject(
                "SELECT id FROM recipe WHERE household_id = ? AND source_url = 'https://example.org/auflauf'",
                Long.class, household);
        jdbc.update("INSERT INTO recipe_ingredient (recipe_id, household_id, name, amount, unit, price, "
                + "category, position, created_at) "
                + "VALUES (?, ?, 'Kartoffeln', 1.5, 'kg', 2.49, 'PRODUCE', 0, now())", recipeId, household);
        Long ingredientId = jdbc.queryForObject(
                "SELECT id FROM recipe_ingredient WHERE recipe_id = ?", Long.class, recipeId);
        jdbc.update("UPDATE meal_plan_entry SET recipe_id = ? WHERE id = ?", recipeId, entryId);
        return new PlanEvening(entryId, ingredientId);
    }

    /** Ein Planabend und die Zutat, aus der er stammt. */
    private record PlanEvening(long entryId, long ingredientId) {
    }
}
