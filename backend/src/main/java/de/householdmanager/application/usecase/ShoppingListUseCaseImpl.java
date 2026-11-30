package de.householdmanager.application.usecase;

import de.householdmanager.application.port.in.MembershipUseCase;
import de.householdmanager.application.port.in.ShoppingListUseCase;
import de.householdmanager.application.port.out.MealPlanRepository;
import de.householdmanager.application.port.out.PantryRepository;
import de.householdmanager.application.port.out.RecipeRepository;
import de.householdmanager.application.port.out.ShoppingListRepository;
import de.householdmanager.domain.model.InvalidShoppingListItemException;
import de.householdmanager.domain.model.MealPlan;
import de.householdmanager.domain.model.MealPlanEntry;
import de.householdmanager.domain.model.PantryMovement;
import de.householdmanager.domain.model.PantryMovementReason;
import de.householdmanager.domain.model.PantryStock;
import de.householdmanager.domain.model.PlanMeal;
import de.householdmanager.domain.model.PortionScaler;
import de.householdmanager.domain.model.Recipe;
import de.householdmanager.domain.model.RecipeCategory;
import de.householdmanager.domain.model.RecipeIngredient;
import de.householdmanager.domain.model.ShoppingListBuilder;
import de.householdmanager.domain.model.ShoppingListCalculator;
import de.householdmanager.domain.model.ShoppingListItem;
import de.householdmanager.domain.model.ShoppingListItemNotFoundException;
import de.householdmanager.domain.model.ShoppingListLine;
import de.householdmanager.domain.model.ShoppingListState;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use Case „Einkaufsliste" — die Ableitung der Liste aus dem aktiven Plan.
 *
 * <p>Die Liste ist eine Ableitung: aktiver Plan + eigene Artikel −
 * Vorratsbestand. Die Zutaten werden je (Name, Einheit) zusammengefasst,
 * die Menge mit dem Portionsfaktor umgerechnet (AC38) und der Vorratsbestand
 * abgezogen (AC40). Die eigenen Artikel sind der einzige eigene Teil: sie
 * überstehen den Wechsel des aktiven Plans (AC42).
 *
 * <p>Ein Abhaken erzeugt den Zustand „besorgt" (das Zustand gehört zur
 * Planperiode — er bleibt sichtbar, bis der Plan wechselt, AC54) und zugleich
 * eine Bestandsbuchung {@code BOUGHT} (AC44).
 */
@Service
@RequiredArgsConstructor
public class ShoppingListUseCaseImpl implements ShoppingListUseCase {

    private final MealPlanRepository mealPlanRepository;
    private final RecipeRepository recipeRepository;
    private final ShoppingListRepository shoppingListRepository;
    private final PantryRepository pantryRepository;
    private final MembershipUseCase membershipUseCase;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public ShoppingListView getShoppingList(String userId, long householdId) {
        membershipUseCase.requireMembership(householdId, userId);
        Optional<MealPlan> active = mealPlanRepository.findActive(householdId);
        List<ShoppingListLine> occurrences = new ArrayList<>();
        LocalDate periodStart = null;
        if (active.isPresent()) {
            periodStart = active.get().periodStart();
            occurrences.addAll(derivedLines(householdId, active.get(), periodStart));
        }
        for (ShoppingListItem item : shoppingListRepository.findOwnItems(householdId)) {
            occurrences.add(new ShoppingListLine(item.name(), item.amount(), item.unit(), item.price(),
                    item.category(), item.id(), null, null, item.checked(), null));
        }
        List<ShoppingListLine> lines = ShoppingListCalculator.aggregate(occurrences,
                pantryRepository.findStocks(householdId));

        Map<RecipeCategory, BigDecimal> sums = new LinkedHashMap<>();
        for (ShoppingListLine line : lines) {
            if (line.category() == null || line.price() == null) {
                continue;
            }
            sums.merge(line.category(), line.price(), BigDecimal::add);
        }
        List<CategorySumView> categorySums = sums.entrySet().stream()
                .map(entry -> new CategorySumView(entry.getKey(), entry.getValue().setScale(2,
                        java.math.RoundingMode.HALF_UP)))
                .toList();
        List<ShoppingListItemView> items = lines.stream()
                .map(line -> new ShoppingListItemView(line.itemId(), line.name(), line.amount(), line.unit(),
                        line.price(), line.category(), line.checked(), line.itemId() != null,
                        line.planEntryId(), line.ingredientId()))
                .toList();
        return new ShoppingListView(items, categorySums, ShoppingListCalculator.total(lines), periodStart);
    }

    @Override
    @Transactional
    public ShoppingListItemView addOwnItem(String userId, long householdId, ItemCommand command) {
        membershipUseCase.requireMembership(householdId, userId);
        if (command == null || command.name() == null || command.name().isBlank()) {
            throw new InvalidShoppingListItemException(
                    "Ein eigener Einkaufsartikel braucht eine Bezeichnung.");
        }
        ShoppingListItem item = shoppingListRepository.addOwnItem(householdId, new ShoppingListItem(null,
                householdId, command.name().trim(), command.amount(),
                command.unit() == null ? null : command.unit().trim(),
                command.price(), command.category(), false, null, Instant.now(clock)));
        return toView(item);
    }

    @Override
    @Transactional
    public void deleteOwnItem(String userId, long householdId, long itemId) {
        membershipUseCase.requireMembership(householdId, userId);
        requireOwnItem(householdId, itemId);
        // Das Löschen verändert den Vorratsbestand nicht (AC53).
        shoppingListRepository.deleteOwnItem(householdId, itemId);
    }

    @Override
    @Transactional
    public void checkOwnItem(String userId, long householdId, long itemId) {
        membershipUseCase.requireMembership(householdId, userId);
        ShoppingListItem item = requireOwnItem(householdId, itemId);
        if (item.checked()) {
            return;
        }
        Instant now = Instant.now(clock);
        shoppingListRepository.markOwnItemChecked(householdId, itemId, true, now);
        bookPurchase(householdId, item.name(), item.unit(), item.amount(), now);
    }

    @Override
    @Transactional
    public void checkEntryIngredient(String userId, long householdId, long planEntryId, long ingredientId) {
        membershipUseCase.requireMembership(householdId, userId);
        MealPlan plan = mealPlanRepository.findActive(householdId)
                .orElseThrow(() -> new ShoppingListItemNotFoundException("Es gibt keinen aktiven Plan."));
        MealPlanEntry entry = plan.entries().stream()
                .filter(candidate -> candidate.id() != null && candidate.id() == planEntryId)
                .findFirst()
                .orElseThrow(() -> new ShoppingListItemNotFoundException(
                        "Der Abend im aktiven Plan existiert nicht."));
        Recipe recipe = recipeRepository.findById(householdId, entry.recipeId() == null ? 0L : entry.recipeId())
                .orElseThrow(() -> new ShoppingListItemNotFoundException(
                        "Das Rezept des Abends existiert nicht."));
        RecipeIngredient ingredient = recipe.ingredients().stream()
                .filter(candidate -> candidate.id() != null && candidate.id() == ingredientId)
                .findFirst()
                .orElseThrow(() -> new ShoppingListItemNotFoundException(
                        "Die Zutat des Abends existiert nicht."));
        LocalDate periodStart = plan.periodStart();
        boolean alreadyBought = shoppingListRepository.findStates(householdId, periodStart).stream()
                .anyMatch(state -> state.planEntryId() == planEntryId && state.ingredientId() == ingredientId);
        if (alreadyBought) {
            return;
        }
        BigDecimal factor = PortionScaler.factor(entry.servings(), recipe.baseServings());
        BigDecimal amount = PortionScaler.amount(ingredient.amount(), factor, ingredient.unit());
        Instant now = Instant.now(clock);
        shoppingListRepository.saveState(new ShoppingListState(null, householdId, periodStart, planEntryId,
                ingredientId, amount, now));
        bookPurchase(householdId, ingredient.name(), ingredient.unit(), amount, now);
    }

    // --- Ableitung ------------------------------------------------------------------------

    /** Die Zeilen aus dem aktiven Plan — die Abhakkennzeichen der Periode sind berücksichtigt. */
    private List<ShoppingListLine> derivedLines(long householdId, MealPlan plan, LocalDate periodStart) {
        Map<Long, Recipe> recipesById = new LinkedHashMap<>();
        for (Recipe recipe : recipeRepository.findByHousehold(householdId)) {
            if (recipe.id() != null) {
                recipesById.put(recipe.id(), recipe);
            }
        }
        List<PlanMeal> meals = new ArrayList<>();
        for (MealPlanEntry entry : plan.entries()) {
            meals.add(new PlanMeal(entry.id(), entry.recipeId(), null, entry.servings()));
        }
        List<ShoppingListLine> lines = ShoppingListBuilder.lines(meals, recipesById);
        Map<String, ShoppingListState> states = new LinkedHashMap<>();
        for (ShoppingListState state : shoppingListRepository.findStates(householdId, periodStart)) {
            states.put(stateKey(state.planEntryId(), state.ingredientId()), state);
        }
        List<ShoppingListLine> marked = new ArrayList<>();
        for (ShoppingListLine line : lines) {
            ShoppingListState state = states.get(stateKey(line.planEntryId(), line.ingredientId()));
            if (state == null) {
                marked.add(line);
            } else {
                marked.add(new ShoppingListLine(line.name(), line.amount(), line.unit(), line.price(),
                        line.category(), line.itemId(), line.planEntryId(), line.ingredientId(), true,
                        state.boughtAmount()));
            }
        }
        return marked;
    }

    private String stateKey(Long planEntryId, Long ingredientId) {
        return (planEntryId == null ? "-" : planEntryId) + "/" + (ingredientId == null ? "-" : ingredientId);
    }

    /** Der Zugang zum Vorratsbestand: der Bestand steigt, der Zugang wird gebucht (AC44). */
    private void bookPurchase(long householdId, String name, String unit, BigDecimal amount, Instant now) {
        if (amount == null || amount.signum() <= 0) {
            return;
        }
        PantryStock stock = pantryRepository.addStock(householdId, name, unit, amount, now);
        pantryRepository.addMovement(new PantryMovement(null, householdId, stock.id(), amount,
                PantryMovementReason.BOUGHT, now));
    }

    private ShoppingListItem requireOwnItem(long householdId, long itemId) {
        return shoppingListRepository.findOwnItems(householdId).stream()
                .filter(item -> item.id() != null && item.id() == itemId)
                .findFirst()
                .orElseThrow(() -> new ShoppingListItemNotFoundException(
                        "Der eigene Einkaufsartikel existiert nicht."));
    }

    private ShoppingListItemView toView(ShoppingListItem item) {
        return new ShoppingListItemView(item.id(), item.name(), item.amount(), item.unit(), item.price(),
                item.category(), item.checked(), true, null, null);
    }
}
