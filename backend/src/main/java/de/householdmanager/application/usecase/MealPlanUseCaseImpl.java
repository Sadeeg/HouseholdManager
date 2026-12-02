package de.householdmanager.application.usecase;

import de.householdmanager.application.port.in.MealPlanUseCase;
import de.householdmanager.application.port.in.MembershipUseCase;
import de.householdmanager.application.port.in.RecipeUseCase;
import de.householdmanager.application.port.out.HouseholdRepository;
import de.householdmanager.application.port.out.HouseholdRuleRepository;
import de.householdmanager.application.port.out.MealPlanDraftRepository;
import de.householdmanager.application.port.out.MealPlanRepository;
import de.householdmanager.application.port.out.PantryRepository;
import de.householdmanager.application.port.out.PlanningModel;
import de.householdmanager.application.port.out.PlanningModel.CandidateRecipe;
import de.householdmanager.application.port.out.PlanningModel.PlanProposal;
import de.householdmanager.application.port.out.PlanningModel.PlanRequest;
import de.householdmanager.application.port.out.PlanningModel.ProposedMeal;
import de.householdmanager.application.port.out.RecipeRepository;
import de.householdmanager.domain.model.DraftNotReleasableException;
import de.householdmanager.domain.model.DraftStatus;
import de.householdmanager.domain.model.Household;
import de.householdmanager.domain.model.HouseholdRule;
import de.householdmanager.domain.model.InvalidRecipeException;
import de.householdmanager.domain.model.MealPlan;
import de.householdmanager.domain.model.MealPlanDraft;
import de.householdmanager.domain.model.MealPlanDraftEntry;
import de.householdmanager.domain.model.MealPlanDraftNotFoundException;
import de.householdmanager.domain.model.MealPlanDraftViolation;
import de.householdmanager.domain.model.MealPlanEntry;
import de.householdmanager.domain.model.ModelUnavailableException;
import de.householdmanager.domain.model.PantryStock;
import de.householdmanager.domain.model.PlanMeal;
import de.householdmanager.domain.model.PlanStatus;
import de.householdmanager.domain.model.Recipe;
import de.householdmanager.domain.model.RecipeCategory;
import de.householdmanager.domain.model.RecipeImportFailedException;
import de.householdmanager.domain.model.RecipeIngredient;
import de.householdmanager.domain.model.RuleType;
import de.householdmanager.domain.model.ShoppingListBuilder;
import de.householdmanager.domain.model.ShoppingListCalculator;
import de.householdmanager.domain.model.ShoppingListLine;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use Case „Plan, Entwürfe und Planbedienung" — die Orchestrierung der
 * Essensplanung.
 *
 * <p>Der Entwurf entsteht aus einem Vorschlag des Modells, den die
 * Anwendung selbst prüft: je Regelart eine Prüffunktion, bis zu drei
 * Nachbesserungen. Die erkannten Verstöße gehören zum Entwurf — geänderte
 * Hausregeln wirken erst für neu erzeugte Entwürfe (AC13).
 *
 * <p>Der Modellaufruf liegt vor der schreibenden Transaktion: das Schreiben
 * übernimmt {@link MealPlanWriter}. Die Datumslogik des Zeitgebers liegt im
 * Adapter, die Anwendung rechnet nur mit der ihr gegebenen Periode.
 */
@Service
@RequiredArgsConstructor
public class MealPlanUseCaseImpl implements MealPlanUseCase {

    /** Ein Entwurf umfasst sieben Abende (AC16). */
    private static final int EVENINGS = 7;

    /** Bis zu drei Nachbesserungen nach dem ersten Vorschlag (AC23). */
    private static final int MAX_REFINEMENTS = 3;

    /** Die Portionszahl, wenn das Modell keine nennt (Issue #45). */
    private static final int DEFAULT_BASE_SERVINGS = 2;

    private final MealPlanRepository mealPlanRepository;
    private final MealPlanDraftRepository mealPlanDraftRepository;
    private final HouseholdRuleRepository householdRuleRepository;
    private final RecipeRepository recipeRepository;
    private final HouseholdRepository householdRepository;
    private final PantryRepository pantryRepository;
    private final PlanningModel planningModel;
    private final RecipeUseCase recipeUseCase;
    private final MembershipUseCase membershipUseCase;
    private final MealPlanWriter mealPlanWriter;
    private final Clock clock;

    // --- Entwurfserzeugung (AC14–AC27) ----------------------------------------------------

    @Override
    public DraftView createDraft(String userId, long householdId) {
        membershipUseCase.requireMembership(householdId, userId);
        LocalDate periodStart = nextPeriodStart(householdId);
        MealPlanDraft draft = generateDraft(householdId, periodStart);
        return toDraftView(draft);
    }

    @Override
    public void createScheduledDraft(long householdId, LocalDate periodStart, LocalDate periodEnd) {
        LocalDate start = periodStart;
        if (periodEnd != null && !periodEnd.isBefore(periodStart)) {
            start = periodEnd.minusDays(EVENINGS - 1L);
        }
        generateDraft(householdId, start);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<LocalDate> activePlanPeriodEnd(long householdId) {
        return mealPlanRepository.findActive(householdId).map(MealPlan::periodEnd);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasOpenDraft(long householdId, LocalDate periodStart) {
        return mealPlanDraftRepository.existsOpenWithPeriodStart(householdId, periodStart);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasOpenDrafts(long householdId) {
        return !mealPlanDraftRepository.findOpen(householdId).isEmpty();
    }

    @Override
    @Transactional(readOnly = true)
    public List<DraftView> listDrafts(String userId, long householdId) {
        membershipUseCase.requireMembership(householdId, userId);
        return mealPlanDraftRepository.findOpen(householdId).stream().map(this::toDraftView).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public DraftView getDraft(String userId, long householdId, long draftId) {
        membershipUseCase.requireMembership(householdId, userId);
        return toDraftView(requireDraft(householdId, draftId));
    }

    @Override
    public DraftView updateDraftServings(String userId, long householdId, long draftId, long entryId,
            int servings) {
        membershipUseCase.requireMembership(householdId, userId);
        if (servings < 1) {
            throw new IllegalArgumentException("Die Portionszahl muss mindestens 1 betragen.");
        }
        MealPlanDraft draft = requireDraft(householdId, draftId);
        List<MealPlanDraftEntry> entries = new ArrayList<>();
        for (MealPlanDraftEntry entry : draft.entries()) {
            if (entry.id() != null && entry.id() == entryId) {
                entries.add(new MealPlanDraftEntry(entry.id(), entry.householdId(), entry.draftId(),
                        entry.planDate(), entry.recipeId(), entry.proposedTitle(), entry.proposedSourceUrl(),
                        servings, entry.position()));
            } else {
                entries.add(entry);
            }
        }
        MealPlanDraft saved = mealPlanWriter.saveDraft(
                withValues(draft, entries, householdId));
        return toDraftView(saved);
    }

    @Override
    public DraftView importDraftRecipe(String userId, long householdId, long draftId, long entryId) {
        membershipUseCase.requireMembership(householdId, userId);
        MealPlanDraft draft = requireDraft(householdId, draftId);
        MealPlanDraftEntry entry = draft.entries().stream()
                .filter(candidate -> candidate.id() != null && candidate.id() == entryId)
                .findFirst()
                .orElseThrow(() -> new MealPlanDraftNotFoundException("Der Abend im Entwurf existiert nicht."));
        if (!entry.recipeMissing()) {
            return toDraftView(draft);
        }
        Long recipeId = importRecipe(userId, householdId, entry);
        List<MealPlanDraftEntry> entries = new ArrayList<>();
        for (MealPlanDraftEntry candidate : draft.entries()) {
            if (candidate.id() != null && candidate.id() == entryId) {
                entries.add(new MealPlanDraftEntry(candidate.id(), candidate.householdId(),
                        candidate.draftId(), candidate.planDate(), recipeId, candidate.proposedTitle(),
                        candidate.proposedSourceUrl(), candidate.servings(), candidate.position()));
            } else {
                entries.add(candidate);
            }
        }
        MealPlanDraft saved = mealPlanWriter.saveDraft(withValues(draft, entries, householdId));
        return toDraftView(saved);
    }

    // --- Freigabe und Planwechsel (AC28–AC33) ----------------------------------------------

    @Override
    public void releaseDraft(String userId, long householdId, long draftId) {
        membershipUseCase.requireMembership(householdId, userId);
        MealPlanDraft draft = requireDraft(householdId, draftId);
        List<MealPlanDraftEntry> missing = draft.entries().stream()
                .filter(MealPlanDraftEntry::recipeMissing).toList();
        if (!missing.isEmpty()) {
            throw new DraftNotReleasableException("Für " + missing.size()
                    + " Gericht(e) fehlt noch das Rezept — der Entwurf ist noch nicht freigebbar.");
        }
        if (draft.hasOpenViolations()) {
            throw new DraftNotReleasableException("Der Entwurf verstößt gegen "
                    + draft.violations().size() + " Hausregel(n) — der Entwurf ist noch nicht freigebbar.");
        }
        Optional<MealPlan> active = mealPlanRepository.findActive(householdId);
        // Der neue Plan beginnt am Abend nach dem letzten Abend des bisherigen (AC33).
        LocalDate start = active.map(plan -> plan.periodEnd().plusDays(1)).orElse(draft.periodStart());
        List<MealPlanEntry> entries = new ArrayList<>();
        for (MealPlanDraftEntry entry : draft.entries()) {
            long offset = entry.planDate().toEpochDay() - draft.periodStart().toEpochDay();
            entries.add(new MealPlanEntry(null, householdId, 0L, start.plusDays(offset), entry.recipeId(),
                    entry.servings(), entry.position()));
        }
        MealPlan newPlan = new MealPlan(null, householdId, PlanStatus.ACTIVE, start,
                start.plusDays(EVENINGS - 1L), entries);
        // Der freigegebene Entwurf trägt die Periode des Plans — die Auswertung
        // liest die Werte der Periode aus ihm.
        MealPlanDraft released = new MealPlanDraft(draft.id(), householdId, DraftStatus.RELEASED, start,
                start.plusDays(EVENINGS - 1L), draft.planValue(), draft.netValue(), draft.entries(),
                draft.violations());
        mealPlanWriter.releaseDraft(newPlan, released);
    }

    @Override
    public void discardDraft(String userId, long householdId, long draftId) {
        membershipUseCase.requireMembership(householdId, userId);
        MealPlanDraft draft = requireDraft(householdId, draftId);
        MealPlanDraft discarded = new MealPlanDraft(draft.id(), householdId, DraftStatus.DISCARDED,
                draft.periodStart(), draft.periodEnd(), draft.planValue(), draft.netValue(), draft.entries(),
                draft.violations());
        mealPlanWriter.discardDraft(discarded);
        // Ein verworfener Entwurf löst sofort eine Neuerzeugung aus (AC31).
        createDraft(userId, householdId);
    }

    // --- Planbedienung (AC34–AC36, AC52) ---------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public Optional<PlanView> getActivePlan(String userId, long householdId) {
        membershipUseCase.requireMembership(householdId, userId);
        return mealPlanRepository.findActive(householdId).map(this::toPlanView);
    }

    /**
     * Markiert einen Abend des aktiven Plans als ausgefallen (AC35, AC36).
     *
     * <p>Semantik: der Plan ist eine geschlossene Folge von sieben Abenden. Wird
     * ein Abend als ausgefallen markiert, **entfällt sein Gericht** aus der
     * Folge und die Gerichte der folgenden Abende **rücken eine Position nach
     * vorn** — so wie es das Protokoll des Issues festhält („Wird ein Abend
     * übersprungen, rutscht die Gerichtfolge einen Tag nach hinten; der Plan
     * bleibt eine geschlossene Folge").
     *
     * <p>Der Plan umfasst danach weiterhin **sieben Abende** (AC36): die
     * Gerichte rücken auf die früheren Abende, und der letzte Abend der Periode
     * bleibt leer. Genau ein Abend trägt kein Gericht, und **kein Gericht geht
     * verloren** — außer dem Gericht des ausgefallenen Abends selbst, das
     * ausfällt.
     *
     * <p>Jede **Zeile** behält ihre Kennung: die Zeile des Gerichts wandert mit
     * dem Gericht auf den früheren Abend, und die Zeile des ausgefallenen
     * Abends trägt am Ende ohne Rezept und ohne Portionen. Damit wird **keine
     * Kennung doppelt vergeben** — der Adapter schreibt nie zwei Abende auf
     * dieselbe Zeile, und kein Gericht geht verloren.
     *
     * <p>Damit trägt der Plan je Abend höchstens ein Gericht, und die
     * Einkaufsliste (aus dem aktiven Plan) führt nur die Gerichte, die
     * tatsächlich gekocht werden.
     */
    @Override
    public PlanView skipEvening(String userId, long householdId, long entryId) {
        membershipUseCase.requireMembership(householdId, userId);
        MealPlan plan = requireActivePlan(householdId);
        List<MealPlanEntry> sorted = sorted(plan);
        int index = indexOf(sorted, entryId);
        List<MealPlanEntry> entries = new ArrayList<>();
        for (int position = 0; position < sorted.size(); position++) {
            LocalDate date = plan.periodStart().plusDays(position);
            if (position < index) {
                // Die Abende vor dem ausgefallenen Abend behalten ihr Gericht.
                MealPlanEntry source = sorted.get(position);
                entries.add(new MealPlanEntry(source.id(), householdId, plan.id(), date, source.recipeId(),
                        source.servings(), position));
            } else if (position < sorted.size() - 1) {
                // Die Gerichte der folgenden Abende rücken eine Position nach
                // vorn — jede Zeile wandert mit ihrem Gericht (AC35).
                MealPlanEntry source = sorted.get(position + 1);
                entries.add(new MealPlanEntry(source.id(), householdId, plan.id(), date, source.recipeId(),
                        source.servings(), position));
            } else {
                // Der letzte Abend bleibt leer: die Zeile des ausgefallenen
                // Abends trägt ihn — ohne Rezept und ohne Portionen (AC36).
                MealPlanEntry source = sorted.get(index);
                entries.add(new MealPlanEntry(source.id(), householdId, plan.id(), date, null, 0, position));
            }
        }
        MealPlan updated = new MealPlan(plan.id(), householdId, plan.status(), plan.periodStart(),
                plan.periodEnd(), entries);
        return toPlanView(mealPlanWriter.savePlan(updated));
    }

    @Override
    public PlanView swapEvenings(String userId, long householdId, long firstEntryId, long secondEntryId) {
        membershipUseCase.requireMembership(householdId, userId);
        MealPlan plan = requireActivePlan(householdId);
        List<MealPlanEntry> sorted = sorted(plan);
        int first = indexOf(sorted, firstEntryId);
        int second = indexOf(sorted, secondEntryId);
        MealPlanEntry firstEntry = sorted.get(first);
        MealPlanEntry secondEntry = sorted.get(second);
        List<MealPlanEntry> entries = new ArrayList<>();
        for (MealPlanEntry entry : sorted) {
            if (entry.id() != null && entry.id() == firstEntryId) {
                entries.add(new MealPlanEntry(entry.id(), householdId, plan.id(), entry.planDate(),
                        secondEntry.recipeId(), secondEntry.servings(), entry.position()));
            } else if (entry.id() != null && entry.id() == secondEntryId) {
                entries.add(new MealPlanEntry(entry.id(), householdId, plan.id(), entry.planDate(),
                        firstEntry.recipeId(), firstEntry.servings(), entry.position()));
            } else {
                entries.add(entry);
            }
        }
        MealPlan updated = new MealPlan(plan.id(), householdId, plan.status(), plan.periodStart(),
                plan.periodEnd(), entries);
        return toPlanView(mealPlanWriter.savePlan(updated));
    }

    @Override
    public PlanView replaceMeal(String userId, long householdId, long entryId, Long recipeId,
            String sourceUrl) {
        membershipUseCase.requireMembership(householdId, userId);
        MealPlan plan = requireActivePlan(householdId);
        Long newRecipeId = recipeId;
        if (newRecipeId == null) {
            if (sourceUrl == null || sourceUrl.isBlank()) {
                throw new IllegalArgumentException("Ein Rezept oder eine Quelle ist erforderlich.");
            }
            newRecipeId = importFromSource(userId, householdId, sourceUrl.trim());
        } else if (recipeRepository.findById(householdId, newRecipeId).isEmpty()) {
            throw new IllegalArgumentException("Das Rezept existiert nicht in diesem Haushalt.");
        }
        List<MealPlanEntry> entries = new ArrayList<>();
        for (MealPlanEntry entry : sorted(plan)) {
            if (entry.id() != null && entry.id() == entryId) {
                entries.add(new MealPlanEntry(entry.id(), householdId, plan.id(), entry.planDate(),
                        newRecipeId, entry.servings(), entry.position()));
            } else {
                entries.add(entry);
            }
        }
        MealPlan updated = new MealPlan(plan.id(), householdId, plan.status(), plan.periodStart(),
                plan.periodEnd(), entries);
        return toPlanView(mealPlanWriter.savePlan(updated));
    }

    @Override
    public PlanView updateActiveServings(String userId, long householdId, long entryId, int servings) {
        membershipUseCase.requireMembership(householdId, userId);
        if (servings < 1) {
            throw new IllegalArgumentException("Die Portionszahl muss mindestens 1 betragen.");
        }
        MealPlan plan = requireActivePlan(householdId);
        List<MealPlanEntry> entries = new ArrayList<>();
        for (MealPlanEntry entry : sorted(plan)) {
            if (entry.id() != null && entry.id() == entryId) {
                entries.add(new MealPlanEntry(entry.id(), householdId, plan.id(), entry.planDate(),
                        entry.recipeId(), servings, entry.position()));
            } else {
                entries.add(entry);
            }
        }
        MealPlan updated = new MealPlan(plan.id(), householdId, plan.status(), plan.periodStart(),
                plan.periodEnd(), entries);
        return toPlanView(mealPlanWriter.savePlan(updated));
    }

    // --- Erzeugung und Prüfung -------------------------------------------------------------

    /**
     * Erzeugt den Entwurf: Vorschlag holen, gegen die Hausregeln prüfen, bei
     * Verstößen nachbessern — bis zu drei Nachbesserungen (AC23). Danach bleibt
     * der Entwurf mit seinen Verstößen liegen und ist nicht freigebbar (AC25).
     *
     * <p>Schlägt der Modellaufruf fehl, entsteht kein Entwurf — der aktive Plan
     * bleibt unverändert (AC27).
     */
    private MealPlanDraft generateDraft(long householdId, LocalDate periodStart) {
        List<HouseholdRule> rules = householdRuleRepository.findByHousehold(householdId);
        Map<Long, Recipe> recipesById = recipesById(householdId);
        List<CandidateRecipe> candidates = recipesById.values().stream()
                .map(recipe -> new CandidateRecipe(recipe.id(), recipe.title(),
                        recipe.ingredients().stream().map(RecipeIngredient::name).toList()))
                .toList();
        String householdName = householdRepository.findById(householdId)
                .map(Household::getName).orElse("Haushalt");
        List<String> recentMeals = recentMealTitles(householdId);

        List<String> previousViolations = List.of();
        List<RuleViolation> found = List.of();
        PlanProposal proposal = null;
        for (int attempt = 0; attempt <= MAX_REFINEMENTS; attempt++) {
            proposal = planningModel.proposePlan(new PlanRequest(householdName, rules, candidates, recentMeals,
                    previousViolations));
            found = checkRules(householdId, proposal, rules, recipesById);
            previousViolations = found.stream().map(RuleViolation::message).toList();
            if (found.isEmpty()) {
                break;
            }
        }

        List<ProposedMeal> meals = proposal == null ? List.of() : proposal.meals();
        if (meals == null || meals.size() < EVENINGS) {
            throw new ModelUnavailableException(
                    "Das Modell hat keinen vollständigen Planvorschlag geliefert.");
        }
        List<MealPlanDraftEntry> entries = new ArrayList<>();
        for (int position = 0; position < EVENINGS; position++) {
            ProposedMeal meal = meals.get(position);
            if (meal == null || (meal.recipeId() == null
                    && (meal.title() == null || meal.title().isBlank()))) {
                throw new ModelUnavailableException(
                        "Das Modell hat keinen vollständigen Planvorschlag geliefert.");
            }
            Recipe recipe = meal.recipeId() == null ? null : recipesById.get(meal.recipeId());
            // Ein Rezept, das dem Haushalt nicht gehört, gilt als fehlend.
            Long recipeId = recipe == null ? null : meal.recipeId();
            entries.add(new MealPlanDraftEntry(null, householdId, 0L, periodStart.plusDays(position),
                    recipeId,
                    recipe != null ? recipe.title() : meal.title(),
                    recipe != null ? recipe.sourceUrl() : knownSourceUrl(recipesById, meal.sourceUrl()),
                    meal.servings() == null || meal.servings() < 1 ? 2 : meal.servings(),
                    position));
        }
        List<MealPlanDraftViolation> violations = found.stream()
                .map(violation -> new MealPlanDraftViolation(null, householdId, 0L, violation.ruleType(),
                        violation.message()))
                .toList();
        MealPlanDraft draft = new MealPlanDraft(null, householdId, DraftStatus.OPEN, periodStart,
                periodStart.plusDays(EVENINGS - 1L), BigDecimal.ZERO, BigDecimal.ZERO, entries, violations);
        return mealPlanWriter.saveDraft(withValues(draft, entries, householdId));
    }

    /**
     * Die Prüfung je Regelart. Jede Verstoßart wird benannt (AC24); eine
     * Regelart ohne Wert wirkt nicht (AC12).
     */
    private List<RuleViolation> checkRules(long householdId, PlanProposal proposal, List<HouseholdRule> rules,
            Map<Long, Recipe> recipesById) {
        List<RuleViolation> violations = new ArrayList<>();
        List<ProposedMeal> meals = proposal == null || proposal.meals() == null ? List.of() : proposal.meals();
        List<PlanMeal> planMeals = new ArrayList<>();
        for (int position = 0; position < meals.size(); position++) {
            ProposedMeal meal = meals.get(position);
            planMeals.add(new PlanMeal((long) position, meal.recipeId(), meal.title(),
                    meal.servings() == null ? 2 : meal.servings()));
        }
        List<ShoppingListLine> occurrences = ShoppingListBuilder.lines(planMeals, recipesById);
        BigDecimal planValue = ShoppingListBuilder.sumOfPrices(occurrences);

        for (HouseholdRule rule : rules) {
            if (rule == null || !rule.hasValue()) {
                continue;
            }
            switch (rule.ruleType()) {
                case EXCLUDE_INGREDIENT -> {
                    List<String> offenders = new ArrayList<>();
                    for (PlanMeal meal : planMeals) {
                        Recipe recipe = meal.recipeId() == null ? null : recipesById.get(meal.recipeId());
                        if (recipe == null) {
                            continue;
                        }
                        for (RecipeIngredient ingredient : recipe.ingredients()) {
                            if (matchesExclusion(ingredient.name(), rule.exclusions())) {
                                offenders.add(ingredient.name());
                            }
                        }
                    }
                    if (!offenders.isEmpty()) {
                        violations.add(new RuleViolation(RuleType.EXCLUDE_INGREDIENT,
                                "Ausgeschlossene Zutat im Plan: " + String.join(", ", offenders) + "."));
                    }
                }
                case MAX_MEAT_DAYS -> {
                    long meatDays = planMeals.stream().filter(meal -> isMeat(recipeOf(meal, recipesById)))
                            .count();
                    BigDecimal limit = rule.numericValue();
                    if (limit != null && BigDecimal.valueOf(meatDays).compareTo(limit) > 0) {
                        violations.add(new RuleViolation(RuleType.MAX_MEAT_DAYS,
                                "Der Plan enthält " + meatDays + " Fleischabend(e), erlaubt sind "
                                        + limit.stripTrailingZeros().toPlainString() + "."));
                    }
                }
                case MAX_ACTIVE_MINUTES -> {
                    BigDecimal limit = rule.numericValue();
                    for (PlanMeal meal : planMeals) {
                        Recipe recipe = recipeOf(meal, recipesById);
                        if (recipe != null && limit != null
                                && BigDecimal.valueOf(recipe.activeMinutes()).compareTo(limit) > 0) {
                            violations.add(new RuleViolation(RuleType.MAX_ACTIVE_MINUTES,
                                    "'" + recipe.title() + "' braucht " + recipe.activeMinutes()
                                            + " aktive Minuten, erlaubt sind "
                                            + limit.stripTrailingZeros().toPlainString() + "."));
                            break;
                        }
                    }
                }
                case MAX_BUDGET -> {
                    BigDecimal limit = rule.numericValue();
                    if (limit != null && planValue.compareTo(limit) > 0) {
                        violations.add(new RuleViolation(RuleType.MAX_BUDGET,
                                "Der Planwert " + planValue.toPlainString() + " Euro übersteigt das Budget von "
                                        + limit.stripTrailingZeros().toPlainString() + " Euro."));
                    }
                }
                case REPEAT_DISTANCE -> {
                    BigDecimal limit = rule.numericValue();
                    if (limit != null) {
                        RepeatedDish repeated = repeatedDish(planMeals, limit);
                        if (repeated != null) {
                            violations.add(new RuleViolation(RuleType.REPEAT_DISTANCE,
                                    "'" + repeated.title() + "' wiederholt sich nach "
                                            + repeated.distanceInDays() + " Tagen — mindestens "
                                            + limit.stripTrailingZeros().toPlainString()
                                            + " Tage Abstand sind erlaubt."));
                        }
                    }
                }
                case MIN_FISH_DAYS -> {
                    long fishDays = planMeals.stream().filter(meal -> isFish(recipeOf(meal, recipesById)))
                            .count();
                    BigDecimal limit = rule.numericValue();
                    if (limit != null && BigDecimal.valueOf(fishDays).compareTo(limit) < 0) {
                        violations.add(new RuleViolation(RuleType.MIN_FISH_DAYS,
                                "Der Plan enthält " + fishDays + " Fischabend(e), nötig sind "
                                        + limit.stripTrailingZeros().toPlainString() + "."));
                    }
                }
                case MIN_VEGETARIAN_DAYS -> {
                    long vegetarianDays = planMeals.stream()
                            .filter(meal -> isVegetarian(recipeOf(meal, recipesById))).count();
                    BigDecimal limit = rule.numericValue();
                    if (limit != null && BigDecimal.valueOf(vegetarianDays).compareTo(limit) < 0) {
                        violations.add(new RuleViolation(RuleType.MIN_VEGETARIAN_DAYS,
                                "Der Plan enthält " + vegetarianDays + " vegetarischen Abend(e), nötig sind "
                                        + limit.stripTrailingZeros().toPlainString() + "."));
                    }
                }
                default -> {
                    // Unbekannte Regelart wirkt nicht.
                }
            }
        }
        return violations;
    }

    private Recipe recipeOf(PlanMeal meal, Map<Long, Recipe> recipesById) {
        return meal.recipeId() == null ? null : recipesById.get(meal.recipeId());
    }

    private boolean isMeat(Recipe recipe) {
        return recipe != null && recipe.ingredients().stream()
                .anyMatch(ingredient -> ingredient.category() == RecipeCategory.MEAT);
    }

    private boolean isFish(Recipe recipe) {
        return recipe != null && recipe.ingredients().stream()
                .anyMatch(ingredient -> ingredient.category() == RecipeCategory.SEAFOOD);
    }

    private boolean isVegetarian(Recipe recipe) {
        return recipe != null && !isMeat(recipe) && !isFish(recipe);
    }

    private boolean matchesExclusion(String name, List<String> exclusions) {
        if (name == null) {
            return false;
        }
        String needle = name.trim().toLowerCase(Locale.ROOT);
        for (String exclusion : exclusions) {
            if (exclusion == null || exclusion.isBlank()) {
                continue;
            }
            String candidate = exclusion.trim().toLowerCase(Locale.ROOT);
            if (needle.equals(candidate) || needle.contains(candidate)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Das Gericht, das sich **zu schnell** wiederholt — oder null.
     *
     * <p>Der Abstand zweier Abende im Plan ist die Zahl der Abende zwischen
     * ihnen: ein Plan trägt einen Abend je Tag. Eine Wiederholung ist erst
     * dann ein Verstoß, wenn ihr Abstand **kleiner** ist als der erlaubte
     * Mindestabstand der Regel. Der eingestellte Wert ist damit eine
     * Obergrenze für die Straffheit der Regel, nicht ihr Gegenteil: Sechs
     * Tage Abstand sind bei einem Mindestabstand von sechs Tagen erlaubt.
     *
     * @param limitDays der erlaubte Mindestabstand in Tagen
     */
    private RepeatedDish repeatedDish(List<PlanMeal> planMeals, BigDecimal limitDays) {
        RepeatedDish worst = null;
        for (int first = 0; first < planMeals.size(); first++) {
            for (int second = first + 1; second < planMeals.size(); second++) {
                PlanMeal one = planMeals.get(first);
                PlanMeal two = planMeals.get(second);
                String titleOne = one.title() == null ? "" : one.title().trim().toLowerCase(Locale.ROOT);
                String titleTwo = two.title() == null ? "" : two.title().trim().toLowerCase(Locale.ROOT);
                boolean sameRecipe = one.recipeId() != null && one.recipeId().equals(two.recipeId());
                boolean sameTitle = !titleOne.isEmpty() && titleOne.equals(titleTwo);
                if (!sameRecipe && !sameTitle) {
                    continue;
                }
                long distance = second - first;
                if (BigDecimal.valueOf(distance).compareTo(limitDays) >= 0) {
                    // Der Abstand ist erlaubt — diese Wiederholung ist kein Verstoß.
                    continue;
                }
                String title = one.title() == null ? two.title() : one.title();
                if (worst == null || distance < worst.distanceInDays()) {
                    worst = new RepeatedDish(title, distance);
                }
            }
        }
        return worst;
    }

    /** Ein Gericht, das sich zu schnell wiederholt, mit seinem Abstand in Tagen. */
    private record RepeatedDish(String title, long distanceInDays) {
    }

    // --- Werte des Entwurfs (AC26) ---------------------------------------------------------

    /** Rechnet die Werte des Entwurfs neu: Planwert und Nettowert. */
    private MealPlanDraft withValues(MealPlanDraft draft, List<MealPlanDraftEntry> entries, long householdId) {
        Map<Long, Recipe> recipesById = recipesById(householdId);
        List<PlanMeal> planMeals = entries.stream()
                .map(entry -> new PlanMeal(entry.id(), entry.recipeId(), entry.proposedTitle(),
                        entry.servings()))
                .toList();
        List<ShoppingListLine> occurrences = ShoppingListBuilder.lines(planMeals, recipesById);
        BigDecimal planValue = ShoppingListBuilder.sumOfPrices(occurrences);
        List<PantryStock> stocks = pantryRepository.findStocks(householdId);
        BigDecimal netValue = ShoppingListCalculator.total(ShoppingListCalculator.aggregate(occurrences, stocks));
        return new MealPlanDraft(draft.id(), householdId, draft.status(), draft.periodStart(), draft.periodEnd(),
                planValue, netValue, entries, draft.violations());
    }

    /** Die Periode des nächsten Entwurfs: nach dem aktiven Plan, sonst ab morgen. */
    private LocalDate nextPeriodStart(long householdId) {
        Optional<MealPlan> active = mealPlanRepository.findActive(householdId);
        if (active.isPresent()) {
            return active.get().periodEnd().plusDays(1);
        }
        return LocalDate.now(clock).plusDays(1);
    }

    /** Der Gerichtsverlauf der letzten Wochen — der aktive Plan ist sein jüngster Teil. */
    private List<String> recentMealTitles(long householdId) {
        Map<Long, Recipe> recipesById = recipesById(householdId);
        return mealPlanRepository.findActive(householdId)
                .map(plan -> sorted(plan).stream()
                        .map(entry -> entry.recipeId() == null ? null : recipesById.get(entry.recipeId()))
                        .filter(java.util.Objects::nonNull)
                        .map(Recipe::title)
                        .toList())
                .orElse(List.of());
    }

    // --- Übersetzung -----------------------------------------------------------------------

    private DraftView toDraftView(MealPlanDraft draft) {
        Map<Long, Recipe> recipesById = recipesById(draft.householdId());
        List<DraftEntryView> entries = draft.entries().stream()
                .map(entry -> {
                    Recipe recipe = entry.recipeId() == null ? null : recipesById.get(entry.recipeId());
                    return new DraftEntryView(entry.id(), entry.planDate(), entry.recipeId(),
                            recipe != null ? recipe.title() : entry.proposedTitle(),
                            recipe != null ? recipe.sourceUrl() : entry.proposedSourceUrl(),
                            entry.servings(), entry.recipeMissing(),
                            recipe != null ? recipe.activeMinutes() : 0);
                })
                .toList();
        List<DraftViolationView> violations = draft.violations().stream()
                .map(violation -> new DraftViolationView(violation.id(), violation.ruleType(),
                        violation.message()))
                .toList();
        long meatDays = draft.entries().stream()
                .filter(entry -> isMeat(entry.recipeId() == null ? null : recipesById.get(entry.recipeId())))
                .count();
        long fishDays = draft.entries().stream()
                .filter(entry -> isFish(entry.recipeId() == null ? null : recipesById.get(entry.recipeId())))
                .count();
        long vegetarianDays = draft.entries().stream()
                .filter(entry -> isVegetarian(entry.recipeId() == null ? null : recipesById.get(entry.recipeId())))
                .count();
        return new DraftView(draft.id(), draft.status().name(), draft.periodStart(), draft.periodEnd(),
                draft.planValue(), draft.netValue(), (int) meatDays, (int) fishDays, (int) vegetarianDays,
                entries, violations);
    }

    private PlanView toPlanView(MealPlan plan) {
        Map<Long, Recipe> recipesById = recipesById(plan.householdId());
        List<PlanEntryView> entries = sorted(plan).stream().map(entry -> {
            Recipe recipe = entry.recipeId() == null ? null : recipesById.get(entry.recipeId());
            return new PlanEntryView(entry.id(), entry.planDate(), entry.recipeId(),
                    recipe != null ? recipe.title() : null, entry.servings(),
                    recipe != null ? recipe.activeMinutes() : 0, entry.recipeId() == null);
        }).toList();
        List<PlanMeal> planMeals = sorted(plan).stream()
                .map(entry -> new PlanMeal(entry.id(), entry.recipeId(), null, entry.servings()))
                .toList();
        BigDecimal planValue = ShoppingListBuilder.sumOfPrices(
                ShoppingListBuilder.lines(planMeals, recipesById));
        return new PlanView(plan.id(), plan.periodStart(), plan.periodEnd(), planValue,
                plan.periodEnd().minusDays(3), entries);
    }

    // --- Hilfen ---------------------------------------------------------------------------

    private MealPlanDraft requireDraft(long householdId, long draftId) {
        return mealPlanDraftRepository.findById(householdId, draftId)
                .orElseThrow(() -> new MealPlanDraftNotFoundException("Der Entwurf existiert nicht."));
    }

    private MealPlan requireActivePlan(long householdId) {
        return mealPlanRepository.findActive(householdId)
                .orElseThrow(() -> new MealPlanDraftNotFoundException("Es gibt keinen aktiven Plan."));
    }

    private Map<Long, Recipe> recipesById(long householdId) {
        Map<Long, Recipe> byId = new LinkedHashMap<>();
        for (Recipe recipe : recipeRepository.findByHousehold(householdId)) {
            if (recipe.id() != null) {
                byId.put(recipe.id(), recipe);
            }
        }
        return byId;
    }

    private List<MealPlanEntry> sorted(MealPlan plan) {
        List<MealPlanEntry> entries = new ArrayList<>(plan.entries());
        entries.sort((one, two) -> Integer.compare(one.position(), two.position()));
        return entries;
    }

    private int indexOf(List<MealPlanEntry> entries, long entryId) {
        for (int position = 0; position < entries.size(); position++) {
            MealPlanEntry entry = entries.get(position);
            if (entry.id() != null && entry.id() == entryId) {
                return position;
            }
        }
        throw new MealPlanDraftNotFoundException("Der Abend im Plan existiert nicht.");
    }

    /**
     * Die Quelle eines vorgeschlagenen Gerichts — nur, wenn sie zu einem Rezept
     * des Haushalts gehört (Issue #45).
     *
     * <p>Das Modell erfindet Quell-URLs: eine erfundene Adresse gehört zu
     * keinem Rezept des Haushalts und wird deshalb nicht in den Entwurf
     * übernommen. Der Entwurf trägt nur eine Quelle, die zu einem Rezept des
     * Haushalts gehört.
     */
    private String knownSourceUrl(Map<Long, Recipe> recipesById, String sourceUrl) {
        if (sourceUrl == null || sourceUrl.isBlank()) {
            return null;
        }
        String url = sourceUrl.trim();
        return recipesById.values().stream()
                .map(Recipe::sourceUrl)
                .filter(known -> known != null && known.equals(url))
                .findFirst()
                .orElse(null);
    }

    /**
     * Das Rezept zu einem Abend des Entwurfs (Issue #45).
     *
     * <p>Es entsteht genau ein Modellaufruf je Übernahme:
     * <ul>
     * <li>Die Quelle gehört zu einem Rezept des Haushalts — dieses Rezept wird
     *     verknüpft, es entsteht kein zweites und kein Modellaufruf.</li>
     * <li>Die Quelle ist erreichbar — das Rezept wird aus ihr abgeleitet
     *     (Extraktion).</li>
     * <li>Es gibt keine erreichbare Quelle — das Rezept entsteht aus dem
     *     Gerichtstitel und trägt keine Quell-URL.</li>
     * </ul>
     *
     * <p>Weder Quelle noch Titel sind ein fachlicher Fehler (400) — kein 503.
     * Ein Modellausfall bleibt ein 503: der Aufwand wird nicht verschluckt.
     */
    private Long importRecipe(String userId, long householdId, MealPlanDraftEntry entry) {
        String sourceUrl = blankToNull(entry.proposedSourceUrl());
        String title = blankToNull(entry.proposedTitle());
        if (sourceUrl != null) {
            Optional<Recipe> known = recipeRepository.findBySourceUrl(householdId, sourceUrl);
            if (known.isPresent()) {
                return known.get().id();
            }
            try {
                return importFromSource(userId, householdId, sourceUrl);
            } catch (RecipeImportFailedException unreachable) {
                // Die Quelle ist nicht erreichbar — sie gilt als „keine Quelle“.
            }
        }
        if (title == null) {
            throw new InvalidRecipeException(
                    "Zu diesem Gericht liegt weder eine erreichbare Quelle noch ein Titel vor — "
                            + "das Rezept kann nicht übernommen werden.");
        }
        return recipeUseCase.importGeneratedRecipe(userId, householdId, title).id();
    }

    /** Übernimmt die Quelle eines Gerichts in den Rezeptbestand. */
    private Long importFromSource(String userId, long householdId, String sourceUrl) {
        RecipeUseCase.ImportProposalView proposal = recipeUseCase.proposeImport(userId, householdId, sourceUrl);
        List<RecipeUseCase.IngredientCommand> ingredients = new ArrayList<>();
        for (RecipeUseCase.IngredientProposalView ingredient : proposal.ingredients()) {
            ingredients.add(new RecipeUseCase.IngredientCommand(ingredient.name(), ingredient.amount(),
                    ingredient.unit(), ingredient.note(), ingredient.price(), ingredient.category()));
        }
        RecipeUseCase.RecipeView recipe = recipeUseCase.saveRecipe(userId, householdId,
                new RecipeUseCase.RecipeCommand(sourceUrl, proposal.title(),
                        orDefault(proposal.baseServings(), DEFAULT_BASE_SERVINGS),
                        orDefault(proposal.activeMinutes(), 0),
                        orDefault(proposal.totalMinutes(), 0),
                        proposal.sourceHint(), ingredients, List.of()));
        return recipe.id();
    }

    /** Der Wert des Modells — oder der Hauswert, wenn das Modell keinen nennt. */
    private int orDefault(Integer value, int fallback) {
        return value == null ? fallback : value;
    }

    /** Der Text — oder null, wenn er leer ist. */
    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** Ein Regelverstoß mit der benannten Verstoßart. */
    private record RuleViolation(RuleType ruleType, String message) {
    }
}
