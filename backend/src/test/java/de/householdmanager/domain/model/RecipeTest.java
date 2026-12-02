package de.householdmanager.domain.model;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Test der Invariante des Rezepts — ohne Framework, ohne Datenbank.
 *
 * <p>Belegt Issue #45: die Quell-URL ist optional (ein aus dem Gerichtstitel
 * erzeugtes Rezept hat keine), Titel und Basisportionenzahl bleiben Pflicht.
 */
class RecipeTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:15:30Z");

    @Test
    void validate_withoutASourceUrl_isAccepted() {
        Recipe recipe = recipe(null, "Kartoffelauflauf", 4);

        assertThatCode(recipe::validate).doesNotThrowAnyException();
    }

    @Test
    void validate_withASourceUrl_isAccepted() {
        Recipe recipe = recipe("https://chef.example/auflauf", "Kartoffelauflauf", 4);

        assertThatCode(recipe::validate).doesNotThrowAnyException();
    }

    @Test
    void validate_withoutATitle_isRejected() {
        Recipe recipe = recipe(null, "  ", 4);

        assertThatThrownBy(recipe::validate)
                .isInstanceOf(InvalidRecipeException.class)
                .hasMessageContaining("Titel");
    }

    @Test
    void validate_withTooFewBaseServings_isRejected() {
        Recipe recipe = recipe(null, "Kartoffelauflauf", 0);

        assertThatThrownBy(recipe::validate)
                .isInstanceOf(InvalidRecipeException.class)
                .hasMessageContaining("Basisportionenzahl");
    }

    @Test
    void validate_withoutAnIngredientName_isRejected() {
        Recipe recipe = new Recipe(null, 1L, null, "Kartoffelauflauf", 4, 30, 75, null,
                List.of(new RecipeIngredient(null, null, "  ", new BigDecimal("1.5"), "kg", null,
                        new BigDecimal("2.49"), RecipeCategory.PRODUCE, 0)),
                List.of(), NOW);

        assertThatThrownBy(recipe::validate)
                .isInstanceOf(InvalidRecipeException.class)
                .hasMessageContaining("Zutat");
    }

    private Recipe recipe(String sourceUrl, String title, int baseServings) {
        return new Recipe(null, 1L, sourceUrl, title, baseServings, 30, 75, null,
                List.of(new RecipeIngredient(null, null, "Kartoffeln", new BigDecimal("1.5"), "kg", null,
                        new BigDecimal("2.49"), RecipeCategory.PRODUCE, 0)),
                List.of(), NOW);
    }
}
