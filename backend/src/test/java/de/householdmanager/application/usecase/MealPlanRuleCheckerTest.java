package de.householdmanager.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import de.householdmanager.application.port.in.MealPlanUseCase.DraftView;
import de.householdmanager.application.port.out.PlanningModel.ProposedMeal;
import de.householdmanager.domain.model.Household;
import de.householdmanager.domain.model.HouseholdRule;
import de.householdmanager.domain.model.Recipe;
import de.householdmanager.domain.model.RecipeCategory;
import de.householdmanager.domain.model.RecipeIngredient;
import de.householdmanager.domain.model.RuleType;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Test des Regelprüfers im Use Case: jede Regelart muss einen Verstoß
 * erkennen können, und eine Regelart ohne Wert darf nicht wirken.
 *
 * <p>Die Prüfung gehört in die Anwendung — der Test ruft den Use Case gegen
 * die nachgebildeten Ports auf, ohne Spring und ohne Datenbank.
 */
class MealPlanRuleCheckerTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:15:30Z");
    private static final long HOUSEHOLD = 1L;
    private static final String MEMBER = "alice";

    private PlanningFakes.Rules rules;
    private PlanningFakes.Recipes recipes;
    private PlanningFakes.Model model;
    private MealPlanUseCaseImpl useCase;

    @BeforeEach
    void setUp() {
        PlanningFakes.Plans plans = new PlanningFakes.Plans();
        PlanningFakes.Drafts drafts = new PlanningFakes.Drafts();
        rules = new PlanningFakes.Rules();
        recipes = new PlanningFakes.Recipes();
        PlanningFakes.Pantry pantry = new PlanningFakes.Pantry();
        model = new PlanningFakes.Model();
        PlanningFakes.Households households = new PlanningFakes.Households();
        households.save(Household.builder().id(HOUSEHOLD).name("Haushalt Müller").build());
        useCase = new MealPlanUseCaseImpl(plans, drafts, rules, recipes, households, pantry, model,
                new PlanningFakes.RecipeUse(), new PlanningFakes.Members(MEMBER),
                new MealPlanWriter(plans, drafts), Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
        givenRecipes();
        // Sieben Abende mit sieben verschiedenen Gerichten; „A" wiederholt sich
        // am siebten Abend — sechs Tage Abstand zum ersten.
        model.setProposal(List.of(
                meal("A", 1L), meal("B", 2L), meal("C", 3L), meal("D", 4L),
                meal("E", 5L), meal("F", 6L), meal("A", 1L)));
    }

    // --- EXCLUDE_INGREDIENT: die Ausschlussliste ---------------------------------------

    @Test
    void excludeIngredient_namesTheExcludedIngredient() {
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.EXCLUDE_INGREDIENT, null, null,
                List.of("Kartoffeln")));

        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.violations()).extracting(violation -> violation.ruleType())
                .contains(RuleType.EXCLUDE_INGREDIENT);
        assertThat(draft.violations().get(0).message()).contains("Kartoffeln");
    }

    @Test
    void excludeIngredient_withoutAMatch_hasNoViolation() {
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.EXCLUDE_INGREDIENT, null, null,
                List.of("Ananas")));

        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.violations()).isEmpty();
    }

    // --- MAX_ACTIVE_MINUTES: die höchste aktive Zeit je Abend --------------------------

    @Test
    void maxActiveMinutes_namesTheDishThatIsTooLong() {
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.MAX_ACTIVE_MINUTES, new BigDecimal("20"),
                null, List.of()));

        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.violations()).extracting(violation -> violation.ruleType())
                .contains(RuleType.MAX_ACTIVE_MINUTES);
        assertThat(draft.violations().get(0).message()).contains("aktive Minuten");
    }

    @Test
    void maxActiveMinutes_withEnoughTime_hasNoViolation() {
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.MAX_ACTIVE_MINUTES, new BigDecimal("60"),
                null, List.of()));

        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.violations()).isEmpty();
    }

    // --- MAX_BUDGET: das höchste Wochenbudget -------------------------------------------

    @Test
    void maxBudget_namesTheExceededBudget() {
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.MAX_BUDGET, new BigDecimal("1"), null, List.of()));

        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.violations()).extracting(violation -> violation.ruleType())
                .contains(RuleType.MAX_BUDGET);
        assertThat(draft.violations().get(0).message()).contains("Budget");
    }

    @Test
    void maxBudget_withinTheBudget_hasNoViolation() {
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.MAX_BUDGET, new BigDecimal("10000"), null,
                List.of()));

        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.violations()).isEmpty();
    }

    // --- MIN_VEGETARIAN_DAYS: die Mindestzahl der vegetarischen Abende -------------------

    @Test
    void minVegetarianDays_namesTheMissingEvenings() {
        // Der Vorschlag trägt vier vegetarische Abende.
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.MIN_VEGETARIAN_DAYS, new BigDecimal("5"),
                null, List.of()));

        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.violations()).extracting(violation -> violation.ruleType())
                .contains(RuleType.MIN_VEGETARIAN_DAYS);
        assertThat(draft.violations().get(0).message()).contains("vegetarischen Abend");
    }

    @Test
    void minVegetarianDays_satisfied_hasNoViolation() {
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.MIN_VEGETARIAN_DAYS, new BigDecimal("4"),
                null, List.of()));

        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.violations()).isEmpty();
    }

    // --- REPEAT_DISTANCE: der Wiederholungsabstand ----------------------------------------

    @Test
    void repeatDistance_namesTheDishThatRepeatsTooSoon() {
        // „A" steht am ersten und am siebten Abend — sechs Tage Abstand.
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.REPEAT_DISTANCE, new BigDecimal("7"), null,
                List.of()));

        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.violations()).extracting(violation -> violation.ruleType())
                .contains(RuleType.REPEAT_DISTANCE);
    }

    @Test
    void repeatDistance_withTheAllowedDistance_hasNoViolation() {
        // Sechs Tage Abstand sind erlaubt — die Regel darf nicht strenger
        // wirken als der eingestellte Wert.
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.REPEAT_DISTANCE, new BigDecimal("6"), null,
                List.of()));

        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.violations()).isEmpty();
    }

    @Test
    void repeatDistance_withTheSameTitleAndWithoutARecipe_namesTheViolation() {
        // Zwei Gerichte mit demselben Titel, aber ohne Rezeptkennung — die
        // Wiederholung muss auch über den Titel erkannt werden.
        model.setProposal(List.of(
                new ProposedMeal("A", null, null, 2), new ProposedMeal("B", null, null, 2),
                new ProposedMeal("C", null, null, 2), new ProposedMeal("D", null, null, 2),
                new ProposedMeal("A", null, null, 2), new ProposedMeal("E", null, null, 2),
                new ProposedMeal("F", null, null, 2)));
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.REPEAT_DISTANCE, new BigDecimal("5"), null,
                List.of()));

        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.violations()).extracting(violation -> violation.ruleType())
                .contains(RuleType.REPEAT_DISTANCE);
        assertThat(draft.violations().get(0).message()).contains("nach 4 Tagen");
    }

    @Test
    void repeatDistance_withThreeOccurrences_namesTheSmallestDistance() {
        // „A" steht am ersten, dritten und siebten Abend — die Abstände sind
        // 2, 4 und 6 Tage. Der kleinste Abstand zählt.
        model.setProposal(List.of(
                new ProposedMeal("A", 1L, null, 2), new ProposedMeal("B", 2L, null, 2),
                new ProposedMeal("A", 1L, null, 2), new ProposedMeal("D", 4L, null, 2),
                new ProposedMeal("E", 5L, null, 2), new ProposedMeal("F", 6L, null, 2),
                new ProposedMeal("A", 1L, null, 2)));
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.REPEAT_DISTANCE, new BigDecimal("3"), null,
                List.of()));

        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.violations()).extracting(violation -> violation.ruleType())
                .contains(RuleType.REPEAT_DISTANCE);
        assertThat(draft.violations().get(0).message()).contains("nach 2 Tagen");
    }

    @Test
    void repeatDistance_withThreeOccurrencesAtTheAllowedDistance_hasNoViolation() {
        model.setProposal(List.of(
                new ProposedMeal("A", 1L, null, 2), new ProposedMeal("B", 2L, null, 2),
                new ProposedMeal("A", 1L, null, 2), new ProposedMeal("D", 4L, null, 2),
                new ProposedMeal("E", 5L, null, 2), new ProposedMeal("F", 6L, null, 2),
                new ProposedMeal("A", 1L, null, 2)));
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.REPEAT_DISTANCE, new BigDecimal("2"), null,
                List.of()));

        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.violations()).isEmpty();
    }

    // --- AC12: eine Regelart ohne Wert wirkt nicht ---------------------------------------

    @Test
    void aRuleWithoutValue_hasNoViolation() {
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.MAX_MEAT_DAYS, null, null, List.of()));
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.EXCLUDE_INGREDIENT, null, null, List.of()));

        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.violations()).isEmpty();
    }

    // --- Hilfen ---------------------------------------------------------------------------

    private ProposedMeal meal(String title, Long recipeId) {
        return new ProposedMeal(title, recipeId, null, 2);
    }

    private void givenRecipes() {
        recipes.save(new Recipe(1L, HOUSEHOLD, "https://example.org/auflauf", "Kartoffelauflauf", 4, 30, 75,
                null, List.of(
                        new RecipeIngredient(11L, 1L, "Kartoffeln", new BigDecimal("1.5"), "kg", null,
                                new BigDecimal("2.49"), RecipeCategory.PRODUCE, 0)), List.of(), FIXED_NOW));
        recipes.save(new Recipe(2L, HOUSEHOLD, "https://example.org/lachs", "Lachs mit Kartoffeln", 2, 20, 40,
                null, List.of(
                        new RecipeIngredient(21L, 2L, "Lachs", new BigDecimal("400"), "g", null,
                                new BigDecimal("8.00"), RecipeCategory.SEAFOOD, 0)), List.of(), FIXED_NOW));
        recipes.save(new Recipe(3L, HOUSEHOLD, "https://example.org/schnitzel", "Schnitzel", 2, 40, 60,
                null, List.of(
                        new RecipeIngredient(31L, 3L, "Schweinebraten", new BigDecimal("500"), "g", null,
                                new BigDecimal("5.00"), RecipeCategory.MEAT, 0)), List.of(), FIXED_NOW));
        recipes.save(new Recipe(4L, HOUSEHOLD, "https://example.org/pfanne", "Gemüsepfanne", 2, 25, 45,
                null, List.of(
                        new RecipeIngredient(41L, 4L, "Paprika", new BigDecimal("2"), "St", null,
                                new BigDecimal("1.00"), RecipeCategory.PRODUCE, 0)), List.of(), FIXED_NOW));
        recipes.save(new Recipe(5L, HOUSEHOLD, "https://example.org/ruehrei", "Rührei", 2, 10, 15,
                null, List.of(
                        new RecipeIngredient(51L, 5L, "Eier", new BigDecimal("4"), "St", null,
                                new BigDecimal("0.50"), RecipeCategory.DAIRY_EGGS, 0)), List.of(), FIXED_NOW));
        recipes.save(new Recipe(6L, HOUSEHOLD, "https://example.org/curry", "Fischcurry", 2, 35, 55,
                null, List.of(
                        new RecipeIngredient(61L, 6L, "Kabeljau", new BigDecimal("300"), "g", null,
                                new BigDecimal("2.00"), RecipeCategory.SEAFOOD, 0)), List.of(), FIXED_NOW));
    }
}
