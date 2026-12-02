package de.householdmanager.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.householdmanager.application.port.in.ShoppingListUseCase.ShoppingListItemView;
import de.householdmanager.application.port.in.ShoppingListUseCase.ShoppingListView;
import de.householdmanager.domain.model.InvalidShoppingListItemException;
import de.householdmanager.domain.model.MealPlan;
import de.householdmanager.domain.model.MealPlanEntry;
import de.householdmanager.domain.model.PantryMovementReason;
import de.householdmanager.domain.model.PantryStock;
import de.householdmanager.domain.model.PlanStatus;
import de.householdmanager.domain.model.Recipe;
import de.householdmanager.domain.model.RecipeCategory;
import de.householdmanager.domain.model.RecipeIngredient;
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
 * <p>Belegt: AC37–AC40 (Ableitung der Liste, Mengen, Summen, Vorratsabzug),
 * AC42 (eigene Artikel überleben den Planwechsel), AC44 (Abhaken erhöht den
 * Bestand) und AC45 (der Planwechsel berechnet die Liste neu).
 */
class ShoppingListUseCaseImplTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:15:30Z");
    private static final long HOUSEHOLD = 1L;
    private static final String MEMBER = "alice";
    private static final LocalDate PERIOD_START = LocalDate.of(2026, 1, 5);

    private PlanningFakes.Plans plans;
    private PlanningFakes.Recipes recipes;
    private PlanningFakes.ShoppingList shoppingList;
    private PlanningFakes.Pantry pantry;
    private ShoppingListUseCaseImpl useCase;

    @BeforeEach
    void setUp() {
        plans = new PlanningFakes.Plans();
        recipes = new PlanningFakes.Recipes();
        shoppingList = new PlanningFakes.ShoppingList();
        pantry = new PlanningFakes.Pantry();
        useCase = new ShoppingListUseCaseImpl(plans, recipes, shoppingList, pantry,
                new PlanningFakes.Members(MEMBER), Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
        recipes.save(new Recipe(1L, HOUSEHOLD, "https://example.org/auflauf", "Kartoffelauflauf", 4, 30, 75,
                null, List.of(
                        new RecipeIngredient(11L, 1L, "Kartoffeln", new BigDecimal("1.5"), "kg", null,
                                new BigDecimal("2.49"), RecipeCategory.PRODUCE, 0),
                        new RecipeIngredient(12L, 1L, "Eier", new BigDecimal("2"), "St", null,
                                new BigDecimal("1.00"), RecipeCategory.DAIRY_EGGS, 1)),
                List.of(), FIXED_NOW));
    }

    // --- AC37: die Gliederung nach Abteilung -----------------------------------------------------

    @Test
    void getShoppingList_groupsByCategoryWithAmountAndPrice() {
        givenActivePlan(4);

        ShoppingListView list = useCase.getShoppingList(MEMBER, HOUSEHOLD);

        assertThat(list.items()).hasSize(2);
        assertThat(list.items()).extracting(item -> item.name()).containsExactly("Kartoffeln", "Eier");
        assertThat(list.items().get(0).category()).isEqualTo(RecipeCategory.PRODUCE);
        assertThat(list.items().get(0).amount()).isEqualByComparingTo("1.5");
        assertThat(list.items().get(0).price()).isEqualByComparingTo("2.49");
    }

    // --- AC38: die Menge folgt der Portionszahl ---------------------------------------------------

    @Test
    void getShoppingList_scalesTheAmountByTheServings() {
        givenActivePlan(2);

        ShoppingListView list = useCase.getShoppingList(MEMBER, HOUSEHOLD);

        // Zwei Portionen bei vier Basisportionen: der Faktor ist 0,5.
        assertThat(list.items().get(0).amount()).isEqualByComparingTo("0.8");
        // Bei Stückzahl-Einheiten wird ganzzahlig gerechnet.
        assertThat(list.items().get(1).amount()).isEqualByComparingTo("1");
    }

    // --- AC39: die Summen -----------------------------------------------------------------------

    @Test
    void getShoppingList_reportsTheCategorySumsAndTheTotal() {
        givenActivePlan(4);

        ShoppingListView list = useCase.getShoppingList(MEMBER, HOUSEHOLD);

        assertThat(list.categorySums()).hasSize(2);
        assertThat(list.categorySums()).extracting(sum -> sum.category())
                .containsExactlyInAnyOrder(RecipeCategory.PRODUCE, RecipeCategory.DAIRY_EGGS);
        assertThat(list.total()).isEqualByComparingTo("3.49");
    }

    // --- AC40: der Vorratsabzug -------------------------------------------------------------------

    @Test
    void getShoppingList_withFullyCoveredIngredient_dropsTheItem() {
        givenActivePlan(4);
        pantry.addStock(HOUSEHOLD, "Kartoffeln", "kg", new BigDecimal("2.0"), FIXED_NOW);

        ShoppingListView list = useCase.getShoppingList(MEMBER, HOUSEHOLD);

        assertThat(list.items()).extracting(item -> item.name()).containsExactly("Eier");
    }

    @Test
    void getShoppingList_withPartlyCoveredIngredient_keepsTheRemainder() {
        givenActivePlan(4);
        pantry.addStock(HOUSEHOLD, "Kartoffeln", "kg", new BigDecimal("1.0"), FIXED_NOW);

        ShoppingListView list = useCase.getShoppingList(MEMBER, HOUSEHOLD);

        assertThat(list.items()).hasSize(2);
        assertThat(list.items().get(0).amount()).isEqualByComparingTo("0.5");
    }

    // --- AC42: eigene Artikel überleben den Planwechsel -----------------------------------------

    @Test
    void ownItems_surviveThePlanChange() {
        givenActivePlan(4);
        useCase.addOwnItem(MEMBER, HOUSEHOLD, new de.householdmanager.application.port.in.ShoppingListUseCase
                .ItemCommand("Geburtstagskerzen", new BigDecimal("1"), "St", new BigDecimal("3.00"),
                RecipeCategory.GROCERIES));

        givenActivePlan(1L, 4, PERIOD_START.plusDays(7));

        ShoppingListView list = useCase.getShoppingList(MEMBER, HOUSEHOLD);
        assertThat(list.items()).extracting(item -> item.name()).contains("Geburtstagskerzen");
    }

    // --- AC44: das Abhaken erhöht den Bestand ------------------------------------------------------

    @Test
    void checkEntryIngredient_increasesThePantryStock() {
        givenActivePlan(4);
        ShoppingListView before = useCase.getShoppingList(MEMBER, HOUSEHOLD);
        long entryId = before.items().get(0).planEntryId();

        useCase.checkEntryIngredient(MEMBER, HOUSEHOLD, entryId, 11L);

        assertThat(pantry.findStocks(HOUSEHOLD)).hasSize(1);
        PantryStock stock = pantry.findStocks(HOUSEHOLD).get(0);
        assertThat(stock.name()).isEqualTo("Kartoffeln");
        assertThat(stock.amount()).isEqualByComparingTo("1.5");
        assertThat(pantry.movements()).hasSize(1);
        assertThat(pantry.movements().get(0).reason()).isEqualTo(PantryMovementReason.BOUGHT);
    }

    @Test
    void checkEntryIngredient_keepsTheItemVisibleAsBought() {
        givenActivePlan(4);
        ShoppingListView before = useCase.getShoppingList(MEMBER, HOUSEHOLD);
        long entryId = before.items().get(0).planEntryId();

        useCase.checkEntryIngredient(MEMBER, HOUSEHOLD, entryId, 11L);

        ShoppingListView after = useCase.getShoppingList(MEMBER, HOUSEHOLD);
        assertThat(after.items()).extracting(item -> item.name()).contains("Kartoffeln");
        assertThat(after.items().stream().filter(item -> item.name().equals("Kartoffeln")).findFirst()
                .orElseThrow().checked()).isTrue();
    }

    // --- AC45: der Planwechsel berechnet die Liste neu ---------------------------------------------

    @Test
    void planChange_recalculatesTheList() {
        givenActivePlan(1L, 4, PERIOD_START);
        assertThat(useCase.getShoppingList(MEMBER, HOUSEHOLD).items()).hasSize(2);

        // Ein neuer aktiver Plan mit einem anderen Gericht.
        recipes.save(new Recipe(2L, HOUSEHOLD, "https://example.org/lachs", "Lachs", 2, 20, 40, null,
                List.of(new RecipeIngredient(21L, 2L, "Lachs", new BigDecimal("400"), "g", null,
                        new BigDecimal("8.00"), RecipeCategory.SEAFOOD, 0)), List.of(), FIXED_NOW));
        givenActivePlan(2L, 2, PERIOD_START.plusDays(7));

        ShoppingListView list = useCase.getShoppingList(MEMBER, HOUSEHOLD);

        assertThat(list.items()).extracting(item -> item.name()).containsExactly("Lachs");
        assertThat(list.periodStart()).isEqualTo(PERIOD_START.plusDays(7));
    }

    // --- AC41, AC46: eigene Artikel ---------------------------------------------------------

    @Test
    void addOwnItem_addsTheItemWithItsAmount() {
        useCase.addOwnItem(MEMBER, HOUSEHOLD, new de.householdmanager.application.port.in.ShoppingListUseCase
                .ItemCommand("Geburtstagskerzen", new BigDecimal("1"), "St", new BigDecimal("3.00"),
                RecipeCategory.GROCERIES));

        ShoppingListView list = useCase.getShoppingList(MEMBER, HOUSEHOLD);
        assertThat(list.items()).extracting(item -> item.name()).contains("Geburtstagskerzen");
        assertThat(list.items().stream().filter(item -> item.name().equals("Geburtstagskerzen")).findFirst()
                .orElseThrow().amount()).isEqualByComparingTo("1");
    }

    @Test
    void addOwnItem_withoutName_isRejectedAndNamed() {
        assertThatThrownBy(() -> useCase.addOwnItem(MEMBER, HOUSEHOLD,
                new de.householdmanager.application.port.in.ShoppingListUseCase.ItemCommand("  ", null, null,
                        null, null)))
                .isInstanceOf(InvalidShoppingListItemException.class)
                .hasMessageContaining("Bezeichnung");
    }

    // --- AC53: ein eigener Artikel wird gelöscht, der Bestand bleibt ----------------------

    @Test
    void deleteOwnItem_removesTheItemAndKeepsThePantryUnchanged() {
        givenActivePlan(4);
        pantry.addStock(HOUSEHOLD, "Mehl", "kg", new BigDecimal("3.0"), FIXED_NOW);
        ShoppingListItemView own = useCase.addOwnItem(MEMBER, HOUSEHOLD,
                new de.householdmanager.application.port.in.ShoppingListUseCase.ItemCommand("Mehl",
                        new BigDecimal("1"), "kg", new BigDecimal("1.00"), RecipeCategory.GROCERIES));

        useCase.deleteOwnItem(MEMBER, HOUSEHOLD, own.id());

        ShoppingListView list = useCase.getShoppingList(MEMBER, HOUSEHOLD);
        assertThat(list.items()).extracting(item -> item.name()).doesNotContain("Mehl");
        // Der Vorratsbestand bleibt unverändert — das Löschen bucht nichts.
        assertThat(pantry.findStocks(HOUSEHOLD)).hasSize(1);
        assertThat(pantry.findStocks(HOUSEHOLD).get(0).amount()).isEqualByComparingTo("3.0");
        assertThat(pantry.movements()).isEmpty();
    }

    // --- AC54: der Abhakzustand überlebt nur die Planperiode ---------------------------------------

    @Test
    void checkedItem_isNoLongerBoughtAfterThePlanChange() {
        givenActivePlan(4);
        ShoppingListView before = useCase.getShoppingList(MEMBER, HOUSEHOLD);
        long entryId = before.items().get(0).planEntryId();
        useCase.checkEntryIngredient(MEMBER, HOUSEHOLD, entryId, 11L);
        assertThat(useCase.getShoppingList(MEMBER, HOUSEHOLD).items().stream()
                .filter(item -> item.name().equals("Kartoffeln")).findFirst().orElseThrow().checked())
                .isTrue();

        // Der aktive Plan wechselt: das Gericht des neuen Plans ist ein anderes.
        recipes.save(new Recipe(2L, HOUSEHOLD, "https://example.org/lachs", "Lachs", 2, 20, 40, null,
                List.of(new RecipeIngredient(21L, 2L, "Lachs", new BigDecimal("400"), "g", null,
                        new BigDecimal("8.00"), RecipeCategory.SEAFOOD, 0)), List.of(), FIXED_NOW));
        givenActivePlan(2L, 2, PERIOD_START.plusDays(7));

        ShoppingListView after = useCase.getShoppingList(MEMBER, HOUSEHOLD);

        // Der Abhakzustand gehört zur Planperiode — nach dem Wechsel ist der
        // Artikel nicht mehr „besorgt" (AC54).
        assertThat(after.items()).extracting(item -> item.name()).containsExactly("Lachs");
        assertThat(after.items()).extracting(item -> item.checked()).containsOnly(false);
    }

    /**
     * Dasselbe Gericht im neuen Plan: der Artikel steht wieder auf der Liste —
     * aber nicht mehr als „besorgt". Der Abhakzustand gehört zur Planperiode.
     */
    @Test
    void theSameDishInTheNewPeriod_isNotBoughtAnymore() {
        givenActivePlan(4);
        ShoppingListView before = useCase.getShoppingList(MEMBER, HOUSEHOLD);
        long entryId = before.items().get(0).planEntryId();
        useCase.checkEntryIngredient(MEMBER, HOUSEHOLD, entryId, 11L);
        // Der Zugang wird wieder entnommen, damit der Artikel auf der Liste steht.
        PantryStock stock = pantry.findStocks(HOUSEHOLD).get(0);
        pantry.saveStock(new PantryStock(stock.id(), HOUSEHOLD, stock.name(), BigDecimal.ZERO, stock.unit(),
                FIXED_NOW));

        // Der aktive Plan wechselt — dasselbe Gericht in der nächsten Periode.
        givenActivePlan(1L, 4, PERIOD_START.plusDays(7));

        ShoppingListView after = useCase.getShoppingList(MEMBER, HOUSEHOLD);

        assertThat(after.items()).extracting(item -> item.name()).containsExactly("Kartoffeln", "Eier");
        assertThat(after.items().stream().filter(item -> item.name().equals("Kartoffeln")).findFirst()
                .orElseThrow().checked()).isFalse();
    }

    // --- Issue #45: ein Rezept ohne Quelle kommt in die Einkaufsliste -------------------------

    @Test
    void getShoppingList_withARecipeWithoutSourceUrl_listsItsIngredients() {
        recipes.save(new Recipe(4L, HOUSEHOLD, null, "Neues Gericht", 2, 20, 40, null,
                List.of(new RecipeIngredient(41L, 4L, "Kartoffeln", new BigDecimal("1.5"), "kg", null,
                        new BigDecimal("2.49"), RecipeCategory.PRODUCE, 0)),
                List.of(), FIXED_NOW));
        givenActivePlan(4L, 2, PERIOD_START);

        ShoppingListView list = useCase.getShoppingList(MEMBER, HOUSEHOLD);

        // Das erzeugte Rezept steht im aktiven Plan — seine Zutaten kommen in die Liste.
        assertThat(list.items()).extracting(item -> item.name()).contains("Kartoffeln");
    }

    // --- Hilfen ---------------------------------------------------------------------------------

    /** Ein aktiver Plan mit einem Abend (Portionszahl 4 = Basisportionen). */
    private void givenActivePlan(int servings) {
        givenActivePlan(1L, servings, PERIOD_START);
    }

    private void givenActivePlan(long recipeId, int servings, LocalDate periodStart) {
        List<MealPlanEntry> entries = List.of(new MealPlanEntry(null, HOUSEHOLD, 0L, periodStart, recipeId,
                servings, 0));
        plans.save(new MealPlan(null, HOUSEHOLD, PlanStatus.ACTIVE, periodStart,
                periodStart.plusDays(6), entries));
    }
}
