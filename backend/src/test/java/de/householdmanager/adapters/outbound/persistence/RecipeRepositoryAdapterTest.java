package de.householdmanager.adapters.outbound.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.householdmanager.domain.model.Recipe;
import de.householdmanager.domain.model.RecipeCategory;
import de.householdmanager.domain.model.RecipeIngredient;
import de.householdmanager.domain.model.RecipeNote;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Test des ausgehenden Adapters gegen eine echte PostgreSQL-Instanz
 * (Testcontainers). Prüft das Mapping und die Trennung der Haushalte (AC5).
 */
@DataJpaTest
@Import(RecipeRepositoryAdapter.class)
@ImportTestcontainers
class RecipeRepositoryAdapterTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private RecipeRepositoryAdapter adapter;

    @Autowired
    private HouseholdJpaRepository householdJpaRepository;

    @Autowired
    private JdbcTemplate jdbc;

    private long householdA;
    private long householdB;

    @BeforeEach
    void giveHouseholds() {
        // Die Fremdschlüssel der Rezept-Tabellen brauchen bestehende Haushalte.
        householdA = givenHousehold("Haushalt A");
        householdB = givenHousehold("Haushalt B");
    }

    @Test
    void save_persistsTheRecipeWithItsIngredientsAndNotes() {
        Recipe saved = adapter.save(recipe(householdA, "https://example.org/auflauf"));

        assertThat(saved.id()).isNotNull();
        Recipe loaded = adapter.findById(householdA, saved.id()).orElseThrow();
        assertThat(loaded.title()).isEqualTo("Kartoffelauflauf");
        assertThat(loaded.sourceUrl()).isEqualTo("https://example.org/auflauf");
        assertThat(loaded.baseServings()).isEqualTo(4);
        assertThat(loaded.activeMinutes()).isEqualTo(30);
        assertThat(loaded.totalMinutes()).isEqualTo(75);
        assertThat(loaded.sourceHint()).isEqualTo("Aus dem eigenen Ofen");
        assertThat(loaded.ingredients()).hasSize(1);
        RecipeIngredient ingredient = loaded.ingredients().get(0);
        assertThat(ingredient.name()).isEqualTo("Kartoffeln");
        assertThat(ingredient.amount()).isEqualByComparingTo("1.5");
        assertThat(ingredient.unit()).isEqualTo("kg");
        assertThat(ingredient.price()).isEqualByComparingTo("2.49");
        assertThat(ingredient.category()).isEqualTo(RecipeCategory.PRODUCE);
        assertThat(loaded.notes()).hasSize(1);
        assertThat(loaded.notes().get(0).text()).isEqualTo("Würzen nicht vergessen");
    }

    @Test
    void findById_isScopedToTheHousehold() {
        Recipe foreign = adapter.save(recipe(householdB, "https://example.org/fremd"));

        assertThat(adapter.findById(householdA, foreign.id())).isEmpty();
        assertThat(adapter.findByHousehold(householdA)).isEmpty();
    }

    @Test
    void findByHousehold_returnsOnlyTheRecipesOfThatHousehold() {
        adapter.save(recipe(householdA, "https://example.org/a"));
        adapter.save(recipe(householdB, "https://example.org/b"));

        assertThat(adapter.findByHousehold(householdA)).hasSize(1);
        assertThat(adapter.findByHousehold(householdA).get(0).sourceUrl())
                .isEqualTo("https://example.org/a");
    }

    @Test
    void existsBySourceUrl_isScopedToTheHousehold() {
        adapter.save(recipe(householdA, "https://example.org/auflauf"));

        assertThat(adapter.existsBySourceUrl(householdA, "https://example.org/auflauf")).isTrue();
        assertThat(adapter.existsBySourceUrl(householdB, "https://example.org/auflauf")).isFalse();
    }

    @Test
    void findBySourceUrl_findsTheRecipeOfTheHousehold() {
        adapter.save(recipe(householdA, "https://example.org/auflauf"));

        assertThat(adapter.findBySourceUrl(householdA, "https://example.org/auflauf")).isPresent();
        assertThat(adapter.findBySourceUrl(householdB, "https://example.org/auflauf")).isEmpty();
        assertThat(adapter.findBySourceUrl(householdA, "https://example.org/unbekannt")).isEmpty();
    }

    // --- Issue #45: das Rezept ohne Quelle ---------------------------------------------

    @Test
    void save_withoutASourceUrl_persistsTheRecipe() {
        Recipe saved = adapter.save(recipeWithoutSource(householdA));

        assertThat(saved.id()).isNotNull();
        Recipe loaded = adapter.findById(householdA, saved.id()).orElseThrow();
        assertThat(loaded.sourceUrl()).isNull();
        assertThat(loaded.title()).isEqualTo("Kartoffelauflauf");
        assertThat(loaded.ingredients()).hasSize(1);
    }

    @Test
    void twoRecipesWithoutASourceUrl_inOneHousehold_arePossible() {
        adapter.save(recipeWithoutSource(householdA));
        adapter.save(recipeWithoutSource(householdA));

        // Postgres nimmt NULL vom eindeutigen Vergleich aus.
        assertThat(adapter.findByHousehold(householdA)).hasSize(2);
    }

    @Test
    void theSameSourceUrlTwiceInOneHousehold_isRejectedByTheDatabase() {
        adapter.save(recipe(householdA, "https://example.org/auflauf"));

        assertThatThrownBy(() -> {
            adapter.save(recipe(householdA, "https://example.org/auflauf"));
            adapter.findByHousehold(householdA); // Flush, der die Verletzung sichtbar macht
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void delete_removesTheRecipeWithItsNotes() {
        Recipe saved = adapter.save(recipe(householdA, "https://example.org/auflauf"));

        adapter.delete(householdA, saved.id());

        assertThat(adapter.findById(householdA, saved.id())).isEmpty();
        // Die Notizen am Rezept werden mitgelöscht (AC51).
        assertThat(countNotes(saved.id())).isZero();
    }

    @Test
    void addNote_writesANoteToTheRecipe() {
        Recipe saved = adapter.save(recipe(householdA, "https://example.org/auflauf"));

        RecipeNote note = adapter.addNote(householdA, saved.id(), "Mehr Salz",
                Instant.parse("2026-02-01T08:00:00Z"));

        assertThat(note.text()).isEqualTo("Mehr Salz");
        assertThat(adapter.findById(householdA, saved.id()).orElseThrow().notes())
                .extracting(RecipeNote::text).contains("Mehr Salz");
    }

    // --- AC51: das Löschen ist gesperrt, solange das Rezept im Plan steht ------

    @Test
    void isUsedInActivePlanOrOpenDraft_isFalseForAnUnusedRecipe() {
        Recipe saved = adapter.save(recipe(householdA, "https://example.org/auflauf"));

        assertThat(adapter.isUsedInActivePlanOrOpenDraft(householdA, saved.id())).isFalse();
    }

    @Test
    void isUsedInActivePlanOrOpenDraft_isTrueWhenTheRecipeStandsInAnActivePlan() {
        Recipe saved = adapter.save(recipe(householdA, "https://example.org/auflauf"));
        givenAPlanWithTheRecipe(householdA, saved.id(), "ACTIVE");

        assertThat(adapter.isUsedInActivePlanOrOpenDraft(householdA, saved.id())).isTrue();
    }

    @Test
    void isUsedInActivePlanOrOpenDraft_isTrueWhenTheRecipeStandsInAnOpenDraft() {
        Recipe saved = adapter.save(recipe(householdA, "https://example.org/auflauf"));
        givenADraftWithTheRecipe(householdA, saved.id(), "OPEN");

        assertThat(adapter.isUsedInActivePlanOrOpenDraft(householdA, saved.id())).isTrue();
    }

    @Test
    void isUsedInActivePlanOrOpenDraft_isFalseWhenThePlanIsNotActive() {
        Recipe saved = adapter.save(recipe(householdA, "https://example.org/auflauf"));
        givenAPlanWithTheRecipe(householdA, saved.id(), "ENDED");

        assertThat(adapter.isUsedInActivePlanOrOpenDraft(householdA, saved.id())).isFalse();
    }

    @Test
    void isUsedInActivePlanOrOpenDraft_isScopedToTheHousehold() {
        Recipe saved = adapter.save(recipe(householdA, "https://example.org/auflauf"));
        givenAPlanWithTheRecipe(householdB, saved.id(), "ACTIVE");

        assertThat(adapter.isUsedInActivePlanOrOpenDraft(householdA, saved.id())).isFalse();
    }

    /** Die Zahl der Notizen am Rezept. */
    private int countNotes(long recipeId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM recipe_note WHERE recipe_id = ?", Integer.class, recipeId);
        return count == null ? 0 : count;
    }

    /** Ein Plan mit dem Rezept als Abend. */
    private void givenAPlanWithTheRecipe(long householdId, long recipeId, String status) {
        Long planId = jdbc.queryForObject(
                "INSERT INTO meal_plan (household_id, status, period_start, period_end, created_at) "
                        + "VALUES (?, ?, DATE '2026-03-02', DATE '2026-03-08', now()) RETURNING id",
                Long.class, householdId, status);
        jdbc.update("INSERT INTO meal_plan_entry "
                + "(household_id, meal_plan_id, plan_date, recipe_id, servings, position, created_at) "
                + "VALUES (?, ?, DATE '2026-03-02', ?, 2, 0, now())",
                householdId, planId, recipeId);
    }

    /** Ein offener Entwurf mit dem Rezept als Abend. */
    private void givenADraftWithTheRecipe(long householdId, long recipeId, String status) {
        Long draftId = jdbc.queryForObject(
                "INSERT INTO meal_plan_draft (household_id, status, period_start, period_end, "
                        + "plan_value, net_value, created_at) "
                        + "VALUES (?, ?, DATE '2026-03-09', DATE '2026-03-15', 0, 0, now()) RETURNING id",
                Long.class, householdId, status);
        jdbc.update("INSERT INTO meal_plan_draft_entry "
                + "(household_id, draft_id, plan_date, recipe_id, servings, position, created_at) "
                + "VALUES (?, ?, DATE '2026-03-09', ?, 2, 0, now())",
                householdId, draftId, recipeId);
    }

    private long givenHousehold(String name) {
        return householdJpaRepository.save(HouseholdJpaEntity.builder()
                .name(name)
                .createdAt(Instant.parse("2026-01-01T00:00:00Z"))
                .createdBy("alice")
                .build()).getId();
    }

    private Recipe recipe(long householdId, String sourceUrl) {
        Instant now = Instant.parse("2026-01-01T10:15:30Z");
        return new Recipe(null, householdId, sourceUrl, "Kartoffelauflauf", 4, 30, 75,
                "Aus dem eigenen Ofen",
                List.of(new RecipeIngredient(null, null, "Kartoffeln", new BigDecimal("1.5"), "kg",
                        null, new BigDecimal("2.49"), RecipeCategory.PRODUCE, 0)),
                List.of(new RecipeNote(null, null, "Würzen nicht vergessen", now)),
                now);
    }

    /** Ein Rezept ohne Quelle — aus dem Gerichtstitel erzeugt (Issue #45). */
    private Recipe recipeWithoutSource(long householdId) {
        Instant now = Instant.parse("2026-01-01T10:15:30Z");
        return new Recipe(null, householdId, null, "Kartoffelauflauf", 4, 30, 75, null,
                List.of(new RecipeIngredient(null, null, "Kartoffeln", new BigDecimal("1.5"), "kg",
                        null, new BigDecimal("2.49"), RecipeCategory.PRODUCE, 0)),
                List.of(), now);
    }
}
