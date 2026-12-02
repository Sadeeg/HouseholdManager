package de.householdmanager.application.usecase;

import de.householdmanager.application.port.in.MembershipUseCase;
import de.householdmanager.application.port.in.RecipeUseCase;
import de.householdmanager.application.port.out.HouseholdRepository;
import de.householdmanager.application.port.out.HouseholdRuleRepository;
import de.householdmanager.application.port.out.MealPlanDraftRepository;
import de.householdmanager.application.port.out.MealPlanRepository;
import de.householdmanager.application.port.out.PantryRepository;
import de.householdmanager.application.port.out.PlanningModel;
import de.householdmanager.application.port.out.PlanningModel.PlanProposal;
import de.householdmanager.application.port.out.PlanningModel.PlanRequest;
import de.householdmanager.application.port.out.PlanningModel.ProposedMeal;
import de.householdmanager.application.port.out.RecipeRepository;
import de.householdmanager.application.port.out.ShoppingListRepository;
import de.householdmanager.domain.model.DraftStatus;
import de.householdmanager.domain.model.Household;
import de.householdmanager.domain.model.HouseholdRule;
import de.householdmanager.domain.model.MealPlan;
import de.householdmanager.domain.model.MealPlanDraft;
import de.householdmanager.domain.model.MealPlanDraftEntry;
import de.householdmanager.domain.model.MealPlanDraftViolation;
import de.householdmanager.domain.model.MealPlanEntry;
import de.householdmanager.domain.model.MembershipRequiredException;
import de.householdmanager.domain.model.PantryMovement;
import de.householdmanager.domain.model.PantryMovementReason;
import de.householdmanager.domain.model.PantryStock;
import de.householdmanager.domain.model.PlanStatus;
import de.householdmanager.domain.model.Recipe;
import de.householdmanager.domain.model.RecipeNote;
import de.householdmanager.domain.model.RuleType;
import de.householdmanager.domain.model.ShoppingListItem;
import de.householdmanager.domain.model.ShoppingListState;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Die nachgebildeten Ports der Planung für die Use-Case-Tests.
 *
 * <p>Kein Spring, keine Datenbank: die Ports sind einfache Speicherabbilder.
 * Die Tests prüfen die Orchestrierung der Anwendung, nicht die Persistenz.
 */
final class PlanningFakes {

    private PlanningFakes() {
    }

    /** Die Pläne im Speicher. */
    static final class Plans implements MealPlanRepository {

        private final Map<Long, MealPlan> byId = new HashMap<>();
        private long nextId = 1;
        private long nextEntryId = 100;

        @Override
        public Optional<MealPlan> findActive(long householdId) {
            return byId.values().stream()
                    .filter(plan -> plan.householdId() == householdId && plan.status() == PlanStatus.ACTIVE)
                    .findFirst();
        }

        @Override
        public Optional<MealPlan> findById(long householdId, long planId) {
            MealPlan plan = byId.get(planId);
            return plan != null && plan.householdId() == householdId ? Optional.of(plan) : Optional.empty();
        }

        @Override
        public MealPlan save(MealPlan plan) {
            // Genau ein aktiver Plan je Haushalt: ein neuer aktiver Plan beendet
            // den bisherigen.
            if (plan.status() == PlanStatus.ACTIVE) {
                findActive(plan.householdId()).ifPresent(active -> byId.put(active.id(), new MealPlan(
                        active.id(), active.householdId(), PlanStatus.ENDED, active.periodStart(),
                        active.periodEnd(), active.entries())));
            }
            long id = plan.id() == null ? nextId++ : plan.id();
            List<MealPlanEntry> entries = new ArrayList<>();
            for (MealPlanEntry entry : plan.entries()) {
                Long entryId = entry.id() != null ? entry.id() : nextEntryId++;
                entries.add(new MealPlanEntry(entryId, plan.householdId(), id, entry.planDate(),
                        entry.recipeId(), entry.servings(), entry.position()));
            }
            MealPlan stored = new MealPlan(id, plan.householdId(), plan.status(), plan.periodStart(),
                    plan.periodEnd(), entries);
            byId.put(id, stored);
            return stored;
        }

        @Override
        public void endActive(long householdId) {
            findActive(householdId).ifPresent(plan -> byId.put(plan.id(), new MealPlan(plan.id(),
                    plan.householdId(), PlanStatus.ENDED, plan.periodStart(), plan.periodEnd(),
                    plan.entries())));
        }
    }

    /** Die Entwürfe im Speicher. */
    static final class Drafts implements MealPlanDraftRepository {

        private final Map<Long, MealPlanDraft> byId = new HashMap<>();
        private long nextId = 1;
        private long nextEntryId = 500;
        private long nextViolationId = 900;

        @Override
        public List<MealPlanDraft> findOpen(long householdId) {
            return byId.values().stream()
                    .filter(draft -> draft.householdId() == householdId && draft.status() == DraftStatus.OPEN)
                    .toList();
        }

        @Override
        public List<MealPlanDraft> findByHousehold(long householdId) {
            return byId.values().stream().filter(draft -> draft.householdId() == householdId).toList();
        }

        @Override
        public Optional<MealPlanDraft> findById(long householdId, long draftId) {
            MealPlanDraft draft = byId.get(draftId);
            return draft != null && draft.householdId() == householdId ? Optional.of(draft) : Optional.empty();
        }

        @Override
        public MealPlanDraft save(MealPlanDraft draft) {
            long id = draft.id() == null ? nextId++ : draft.id();
            List<MealPlanDraftEntry> entries = new ArrayList<>();
            for (MealPlanDraftEntry entry : draft.entries()) {
                Long entryId = entry.id() != null ? entry.id() : nextEntryId++;
                entries.add(new MealPlanDraftEntry(entryId, draft.householdId(), id, entry.planDate(),
                        entry.recipeId(), entry.proposedTitle(), entry.proposedSourceUrl(), entry.servings(),
                        entry.position()));
            }
            List<MealPlanDraftViolation> violations = new ArrayList<>();
            for (MealPlanDraftViolation violation : draft.violations()) {
                violations.add(new MealPlanDraftViolation(violation.id() == null ? nextViolationId++ : violation.id(),
                        draft.householdId(), id, violation.ruleType(), violation.message()));
            }
            MealPlanDraft stored = new MealPlanDraft(id, draft.householdId(), draft.status(), draft.periodStart(),
                    draft.periodEnd(), draft.planValue(), draft.netValue(), entries, violations);
            byId.put(id, stored);
            return stored;
        }

        @Override
        public void delete(long householdId, long draftId) {
            byId.remove(draftId);
        }

        @Override
        public boolean existsOpenWithPeriodStart(long householdId, LocalDate periodStart) {
            return findOpen(householdId).stream().anyMatch(draft -> draft.periodStart().equals(periodStart));
        }
    }

    /** Der Rezeptbestand im Speicher. */
    static final class Recipes implements RecipeRepository {

        private final Map<Long, Recipe> byId = new HashMap<>();
        private long nextId = 1;

        @Override
        public Optional<Recipe> findById(long householdId, long recipeId) {
            Recipe recipe = byId.get(recipeId);
            return recipe != null && recipe.householdId() == householdId ? Optional.of(recipe) : Optional.empty();
        }

        @Override
        public List<Recipe> findByHousehold(long householdId) {
            return byId.values().stream().filter(recipe -> recipe.householdId() == householdId).toList();
        }

        @Override
        public boolean existsBySourceUrl(long householdId, String sourceUrl) {
            return byId.values().stream().anyMatch(recipe -> recipe.householdId() == householdId
                    && java.util.Objects.equals(recipe.sourceUrl(), sourceUrl));
        }

        @Override
        public Optional<Recipe> findBySourceUrl(long householdId, String sourceUrl) {
            return byId.values().stream()
                    .filter(recipe -> recipe.householdId() == householdId
                            && java.util.Objects.equals(recipe.sourceUrl(), sourceUrl))
                    .findFirst();
        }

        @Override
        public Recipe save(Recipe recipe) {
            long id = recipe.id() == null ? nextId++ : recipe.id();
            Recipe stored = new Recipe(id, recipe.householdId(), recipe.sourceUrl(), recipe.title(),
                    recipe.baseServings(), recipe.activeMinutes(), recipe.totalMinutes(), recipe.sourceHint(),
                    recipe.ingredients(), recipe.notes(), recipe.createdAt());
            byId.put(id, stored);
            return stored;
        }

        @Override
        public boolean isUsedInActivePlanOrOpenDraft(long householdId, long recipeId) {
            return false;
        }

        @Override
        public void delete(long householdId, long recipeId) {
            byId.remove(recipeId);
        }

        @Override
        public RecipeNote addNote(long householdId, long recipeId, String text, Instant createdAt) {
            return new RecipeNote(nextId++, recipeId, text, createdAt);
        }
    }

    /** Die Hausregeln im Speicher. */
    static final class Rules implements HouseholdRuleRepository {

        private final Map<RuleType, HouseholdRule> byType = new HashMap<>();

        @Override
        public List<HouseholdRule> findByHousehold(long householdId) {
            return List.copyOf(byType.values());
        }

        @Override
        public void replace(long householdId, List<HouseholdRule> rules) {
            byType.clear();
            for (HouseholdRule rule : rules) {
                byType.put(rule.ruleType(), rule);
            }
        }

        /** Setzt eine Regel — der Test legt sie an. */
        void put(HouseholdRule rule) {
            byType.put(rule.ruleType(), rule);
        }
    }

    /** Die Haushalte im Speicher. */
    static final class Households implements HouseholdRepository {

        private final Map<Long, Household> byId = new HashMap<>();

        @Override
        public List<Household> findAll() {
            return List.copyOf(byId.values());
        }

        @Override
        public Optional<Household> findById(long id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public List<Household> findByCreatedBy(String userId) {
            return List.of();
        }

        @Override
        public List<Household> findWithSource() {
            return List.of();
        }

        @Override
        public Household save(Household household) {
            byId.put(household.getId(), household);
            return household;
        }
    }

    /** Der Vorratsbestand im Speicher. */
    static final class Pantry implements PantryRepository {

        private final Map<Long, PantryStock> byId = new HashMap<>();
        private final List<PantryMovement> movements = new ArrayList<>();
        private long nextId = 1;

        @Override
        public List<PantryStock> findStocks(long householdId) {
            return byId.values().stream().filter(stock -> stock.householdId() == householdId).toList();
        }

        @Override
        public Optional<PantryStock> findStock(long householdId, long stockId) {
            PantryStock stock = byId.get(stockId);
            return stock != null && stock.householdId() == householdId ? Optional.of(stock) : Optional.empty();
        }

        @Override
        public PantryStock saveStock(PantryStock stock) {
            long id = stock.id() == null ? nextId++ : stock.id();
            PantryStock stored = new PantryStock(id, stock.householdId(), stock.name(), stock.amount(),
                    stock.unit(), stock.updatedAt());
            byId.put(id, stored);
            return stored;
        }

        @Override
        public PantryStock addStock(long householdId, String name, String unit, BigDecimal amount,
                Instant updatedAt) {
            Optional<PantryStock> existing = byId.values().stream()
                    .filter(stock -> stock.householdId() == householdId && stock.name().equals(name)
                            && stock.unit().equals(unit))
                    .findFirst();
            if (existing.isPresent()) {
                PantryStock stock = existing.get();
                return saveStock(new PantryStock(stock.id(), householdId, name,
                        stock.amount().add(amount), unit, updatedAt));
            }
            return saveStock(new PantryStock(null, householdId, name, amount, unit, updatedAt));
        }

        @Override
        public PantryMovement addMovement(PantryMovement movement) {
            PantryMovement stored = new PantryMovement((long) movements.size() + 1, movement.householdId(),
                    movement.stockId(), movement.amount(), movement.reason(), movement.createdAt());
            movements.add(stored);
            return stored;
        }

        /** Die gebuchten Bewegungen — der Test prüft sie. */
        List<PantryMovement> movements() {
            return List.copyOf(movements);
        }
    }

    /** Die Einkaufsliste im Speicher. */
    static final class ShoppingList implements ShoppingListRepository {

        private final Map<Long, ShoppingListItem> items = new HashMap<>();
        private final List<ShoppingListState> states = new ArrayList<>();
        private long nextId = 1;

        @Override
        public List<ShoppingListItem> findOwnItems(long householdId) {
            return items.values().stream().filter(item -> item.householdId() == householdId).toList();
        }

        @Override
        public ShoppingListItem addOwnItem(long householdId, ShoppingListItem item) {
            ShoppingListItem stored = new ShoppingListItem(nextId++, householdId, item.name(), item.amount(),
                    item.unit(), item.price(), item.category(), item.checked(), item.checkedAt(), item.createdAt());
            items.put(stored.id(), stored);
            return stored;
        }

        @Override
        public void deleteOwnItem(long householdId, long itemId) {
            items.remove(itemId);
        }

        @Override
        public void markOwnItemChecked(long householdId, long itemId, boolean checked, Instant checkedAt) {
            ShoppingListItem item = items.get(itemId);
            if (item != null) {
                items.put(itemId, new ShoppingListItem(item.id(), item.householdId(), item.name(), item.amount(),
                        item.unit(), item.price(), item.category(), checked, checked ? checkedAt : null,
                        item.createdAt()));
            }
        }

        @Override
        public List<ShoppingListState> findStates(long householdId, LocalDate periodStart) {
            if (periodStart == null) {
                return List.of();
            }
            return states.stream()
                    .filter(state -> state.householdId() == householdId && state.periodStart().equals(periodStart))
                    .toList();
        }

        @Override
        public ShoppingListState saveState(ShoppingListState state) {
            ShoppingListState stored = new ShoppingListState((long) states.size() + 1, state.householdId(),
                    state.periodStart(), state.planEntryId(), state.ingredientId(), state.boughtAmount(),
                    state.boughtAt());
            states.add(stored);
            return stored;
        }
    }

    /** Das Modell im Speicher: ein festgelegter Vorschlag, gezählt. */
    static final class Model implements PlanningModel {

        private PlanProposal proposal = new PlanProposal(List.of());
        private RuntimeException failure;
        private int calls;
        private PlanRequest lastRequest;

        @Override
        public RecipeProposal proposeRecipe(RecipeExtractionRequest request) {
            throw new UnsupportedOperationException("Die Rezeptextraktion gehört nicht zu diesem Test.");
        }

        @Override
        public RecipeProposal composeRecipe(String dishTitle) {
            throw new UnsupportedOperationException("Die Rezeptkomposition gehört nicht zu diesem Test.");
        }

        @Override
        public PlanProposal proposePlan(PlanRequest request) {
            calls++;
            lastRequest = request;
            if (failure != null) {
                throw failure;
            }
            return proposal;
        }

        void setProposal(List<ProposedMeal> meals) {
            this.proposal = new PlanProposal(meals);
        }

        void setFailure(RuntimeException failure) {
            this.failure = failure;
        }

        int calls() {
            return calls;
        }

        PlanRequest lastRequest() {
            return lastRequest;
        }
    }

    /** Die Rezeptverwaltung im Speicher — für den Import aus dem Entwurf. */
    static final class RecipeUse implements RecipeUseCase {

        private long nextId = 1;
        private final List<String> proposedUrls = new ArrayList<>();
        private final List<RecipeCommand> saved = new ArrayList<>();
        private final List<String> generatedTitles = new ArrayList<>();
        private RuntimeException proposalFailure;
        private RuntimeException generationFailure;
        private int modelCalls;

        @Override
        public List<RecipeSummaryView> listRecipes(String userId, long householdId, String query,
                de.householdmanager.domain.model.RecipeCategory category) {
            return List.of();
        }

        @Override
        public RecipeView getRecipe(String userId, long householdId, long recipeId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public ImportProposalView proposeImport(String userId, long householdId, String sourceUrl) {
            proposedUrls.add(sourceUrl);
            if (proposalFailure != null) {
                // Die Quelle ist nicht erreichbar — das Modell läuft gar nicht.
                throw proposalFailure;
            }
            modelCalls++;
            return new ImportProposalView(sourceUrl, "Kartoffelauflauf", 4, 30, 75, null,
                    List.of(new IngredientProposalView("Kartoffeln", new BigDecimal("1.5"), "kg", null,
                            new BigDecimal("2.49"), de.householdmanager.domain.model.RecipeCategory.PRODUCE)),
                    List.of());
        }

        @Override
        public RecipeView saveRecipe(String userId, long householdId, RecipeCommand command) {
            saved.add(command);
            return new RecipeView(nextId++, command.sourceUrl(), command.title(), command.baseServings(),
                    command.activeMinutes(), command.totalMinutes(), command.sourceHint(), List.of(), List.of(),
                    Instant.now());
        }

        @Override
        public RecipeView importGeneratedRecipe(String userId, long householdId, String dishTitle) {
            generatedTitles.add(dishTitle);
            modelCalls++;
            if (generationFailure != null) {
                throw generationFailure;
            }
            return new RecipeView(nextId++, null, dishTitle, 4, 30, 75, null, List.of(), List.of(),
                    Instant.now());
        }

        /** Die Quellen, die zum Vorschlag angefragt wurden. */
        List<String> proposedUrls() {
            return List.copyOf(proposedUrls);
        }

        /** Die bestätigten Rezepte, die gespeichert wurden. */
        List<RecipeCommand> saved() {
            return List.copyOf(saved);
        }

        /** Die Gerichtstitel, zu denen ein Rezept erzeugt wurde. */
        List<String> generatedTitles() {
            return List.copyOf(generatedTitles);
        }

        /** Die Zahl der Modellaufrufe — je Übernahme genau einer. */
        int modelCalls() {
            return modelCalls;
        }

        /** Die Quelle ist nicht erreichbar — der Vorschlag scheitert. */
        void failProposal(RuntimeException failure) {
            this.proposalFailure = failure;
        }

        /** Das Modell ist nicht erreichbar — die Erzeugung scheitert. */
        void failGeneration(RuntimeException failure) {
            this.generationFailure = failure;
        }

        @Override
        public void deleteRecipe(String userId, long householdId, long recipeId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<NoteView> listNotes(String userId, long householdId, long recipeId) {
            return List.of();
        }

        @Override
        public NoteView addNote(String userId, long householdId, long recipeId, String text) {
            throw new UnsupportedOperationException();
        }
    }

    /** Die Mitgliedschaft: nur die genannten Personen sind Mitglieder. */
    static final class Members implements MembershipUseCase {

        private final Set<String> members = new HashSet<>();

        Members(String... members) {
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
