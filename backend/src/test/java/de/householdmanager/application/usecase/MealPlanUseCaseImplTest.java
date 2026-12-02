package de.householdmanager.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.householdmanager.application.port.in.MealPlanUseCase.DraftView;
import de.householdmanager.application.port.in.MealPlanUseCase.PlanEntryView;
import de.householdmanager.application.port.in.MealPlanUseCase.PlanView;
import de.householdmanager.application.port.out.PlanningModel.ProposedMeal;
import de.householdmanager.domain.model.DraftNotReleasableException;
import de.householdmanager.domain.model.DraftStatus;
import de.householdmanager.domain.model.Household;
import de.householdmanager.domain.model.HouseholdRule;
import de.householdmanager.domain.model.InvalidRecipeException;
import de.householdmanager.domain.model.MealPlan;
import de.householdmanager.domain.model.MealPlanDraft;
import de.householdmanager.domain.model.MealPlanDraftEntry;
import de.householdmanager.domain.model.ModelUnavailableException;
import de.householdmanager.domain.model.Recipe;
import de.householdmanager.domain.model.RecipeCategory;
import de.householdmanager.domain.model.RecipeImportFailedException;
import de.householdmanager.domain.model.RecipeIngredient;
import de.householdmanager.domain.model.RuleType;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Test des Use Cases gegen ausgehende Ports — ohne Spring, ohne Datenbank.
 *
 * <p>Belegt: AC13 (geänderte Regel wirkt erst auf neue Entwürfe), AC14
 * (Entwurf für eine Periode), AC16–AC27 (Erzeugung, Prüfung, Nachbesserung),
 * AC30–AC36 (Verwerfen, Freigabe, Planwechsel, Planbedienung) und AC52 (Gericht
 * ersetzen).
 */
class MealPlanUseCaseImplTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:15:30Z");
    private static final long HOUSEHOLD = 1L;
    private static final String MEMBER = "alice";
    private static final LocalDate TODAY = LocalDate.of(2026, 1, 1);

    private PlanningFakes.Plans plans;
    private PlanningFakes.Drafts drafts;
    private PlanningFakes.Rules rules;
    private PlanningFakes.Recipes recipes;
    private PlanningFakes.Pantry pantry;
    private PlanningFakes.Model model;
    private PlanningFakes.RecipeUse recipeUse;
    private MealPlanUseCaseImpl useCase;

    @BeforeEach
    void setUp() {
        plans = new PlanningFakes.Plans();
        drafts = new PlanningFakes.Drafts();
        rules = new PlanningFakes.Rules();
        recipes = new PlanningFakes.Recipes();
        pantry = new PlanningFakes.Pantry();
        model = new PlanningFakes.Model();
        PlanningFakes.Households households = new PlanningFakes.Households();
        households.save(Household.builder().id(HOUSEHOLD).name("Haushalt Müller").build());
        recipeUse = new PlanningFakes.RecipeUse();
        useCase = new MealPlanUseCaseImpl(plans, drafts, rules, recipes, households, pantry, model,
                recipeUse, new PlanningFakes.Members(MEMBER),
                new MealPlanWriter(plans, drafts), Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
        givenRecipes();
        model.setProposal(sevenMeals(1L, 2L, 3L, 1L, 2L, 1L, 1L));
    }

    // --- AC16, AC17, AC18: der Entwurf --------------------------------------------------------

    @Test
    void createDraft_coversSevenEvenings() {
        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.entries()).hasSize(7);
        assertThat(draft.periodStart()).isEqualTo(TODAY.plusDays(1));
        assertThat(draft.periodEnd()).isEqualTo(TODAY.plusDays(7));
    }

    @Test
    void createDraft_carriesExactlyOneDishPerEvening() {
        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.entries()).allSatisfy(entry -> {
            assertThat(entry.title()).isNotBlank();
            assertThat(entry.planDate()).isNotNull();
        });
        assertThat(draft.entries().stream().map(entry -> entry.planDate()).distinct()).hasSize(7);
    }

    @Test
    void createDraft_carriesTheServingsOfTheHousehold() {
        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.entries()).allSatisfy(entry -> assertThat(entry.servings()).isEqualTo(2));
    }

    // --- AC20: das fehlende Rezept -----------------------------------------------------------

    @Test
    void createDraft_marksTheDishWithoutRecipe() {
        model.setProposal(List.of(new ProposedMeal("Neues Gericht", null, "https://example.org/neu", 2),
                new ProposedMeal("Kartoffelauflauf", 1L, null, 2), new ProposedMeal("Kartoffelauflauf", 1L, null, 2),
                new ProposedMeal("Kartoffelauflauf", 1L, null, 2), new ProposedMeal("Kartoffelauflauf", 1L, null, 2),
                new ProposedMeal("Kartoffelauflauf", 1L, null, 2), new ProposedMeal("Kartoffelauflauf", 1L, null, 2)));

        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.entries().get(0).recipeMissing()).isTrue();
        // Die erfundene Adresse des Modells gelangt nicht in den Entwurf
        // (Issue #45).
        assertThat(draft.entries().get(0).sourceUrl()).isNull();
        assertThat(draft.entries().get(1).recipeMissing()).isFalse();
    }

    // --- AC22, AC25: die Freigabe ist gesperrt ------------------------------------------------

    @Test
    void release_withMissingRecipe_isRejected() {
        model.setProposal(List.of(new ProposedMeal("Neues Gericht", null, "https://example.org/neu", 2),
                new ProposedMeal("Kartoffelauflauf", 1L, null, 2), new ProposedMeal("Kartoffelauflauf", 1L, null, 2),
                new ProposedMeal("Kartoffelauflauf", 1L, null, 2), new ProposedMeal("Kartoffelauflauf", 1L, null, 2),
                new ProposedMeal("Kartoffelauflauf", 1L, null, 2), new ProposedMeal("Kartoffelauflauf", 1L, null, 2)));
        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThatThrownBy(() -> useCase.releaseDraft(MEMBER, HOUSEHOLD, draft.id()))
                .isInstanceOf(DraftNotReleasableException.class);
    }

    @Test
    void release_withOpenViolation_isRejected() {
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.MAX_MEAT_DAYS, BigDecimal.ZERO, null, List.of()));
        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.violations()).isNotEmpty();
        assertThatThrownBy(() -> useCase.releaseDraft(MEMBER, HOUSEHOLD, draft.id()))
                .isInstanceOf(DraftNotReleasableException.class);
    }

    // --- AC23, AC24: die Nachbesserung --------------------------------------------------------

    @Test
    void createDraft_refinesUpToThreeTimesAndKeepsTheViolations() {
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.MAX_MEAT_DAYS, BigDecimal.ZERO, null, List.of()));

        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        // Der erste Vorschlag und bis zu drei Nachbesserungen.
        assertThat(model.calls()).isEqualTo(4);
        assertThat(draft.violations()).hasSize(1);
        assertThat(draft.violations().get(0).ruleType()).isEqualTo(RuleType.MAX_MEAT_DAYS);
        assertThat(draft.violations().get(0).message()).contains("Fleischabend");
    }

    @Test
    void createDraft_passesTheViolationsIntoTheNextRequest() {
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.MAX_MEAT_DAYS, BigDecimal.ZERO, null, List.of()));

        useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(model.lastRequest().previousViolations()).isNotEmpty();
        assertThat(model.lastRequest().previousViolations().get(0)).contains("Fleischabend");
    }

    @Test
    void createDraft_namesEveryViolationType() {
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.MAX_MEAT_DAYS, BigDecimal.ZERO, null, List.of()));
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.MIN_FISH_DAYS, new BigDecimal("7"), null, List.of()));

        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.violations()).extracting(violation -> violation.ruleType())
                .contains(RuleType.MAX_MEAT_DAYS, RuleType.MIN_FISH_DAYS);
    }

    @Test
    void createDraft_withoutRules_hasNoViolations() {
        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.violations()).isEmpty();
        assertThat(model.calls()).isEqualTo(1);
    }

    // --- AC26: die Werte des Entwurfs --------------------------------------------------------

    @Test
    void createDraft_reportsTheValuesAndTheDistribution() {
        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(draft.planValue()).isEqualByComparingTo("28.00");
        assertThat(draft.netValue()).isEqualByComparingTo("28.00");
        assertThat(draft.meatDays()).isEqualTo(1);
        assertThat(draft.fishDays()).isEqualTo(2);
        assertThat(draft.vegetarianDays()).isEqualTo(4);
        assertThat(draft.entries().get(0).activeMinutes()).isEqualTo(30);
    }

    // --- AC27: der Modellfehler ---------------------------------------------------------------

    @Test
    void createDraft_withModelFailure_createsNoDraft() {
        model.setFailure(new ModelUnavailableException("kein Modellzugang"));

        assertThatThrownBy(() -> useCase.createDraft(MEMBER, HOUSEHOLD))
                .isInstanceOf(ModelUnavailableException.class);

        assertThat(drafts.findOpen(HOUSEHOLD)).isEmpty();
    }

    @Test
    void createDraft_withModelFailure_leavesTheActivePlanUnchanged() {
        MealPlan active = plans.save(new MealPlan(null, HOUSEHOLD, de.householdmanager.domain.model.PlanStatus.ACTIVE,
                TODAY.minusDays(6), TODAY, List.of()));
        model.setFailure(new ModelUnavailableException("kein Modellzugang"));

        assertThatThrownBy(() -> useCase.createDraft(MEMBER, HOUSEHOLD))
                .isInstanceOf(ModelUnavailableException.class);

        assertThat(plans.findActive(HOUSEHOLD)).isPresent();
        assertThat(plans.findActive(HOUSEHOLD).get().id()).isEqualTo(active.id());
    }

    // --- AC13: geänderte Regeln wirken erst auf neue Entwürfe ---------------------------------

    @Test
    void changedRule_doesNotAffectAnExistingDraft() {
        rules.put(new HouseholdRule(null, HOUSEHOLD, RuleType.MAX_MEAT_DAYS, BigDecimal.ZERO, null, List.of()));
        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);
        assertThat(draft.violations()).hasSize(1);

        rules.replace(HOUSEHOLD, List.of());

        DraftView reread = useCase.getDraft(MEMBER, HOUSEHOLD, draft.id());
        assertThat(reread.violations()).hasSize(1);
    }

    // --- AC14: der Entwurf für eine Periode ----------------------------------------------------

    @Test
    void createScheduledDraft_createsADraftForTheGivenPeriod() {
        useCase.createScheduledDraft(HOUSEHOLD, TODAY.plusDays(3), TODAY.plusDays(9));

        assertThat(drafts.findOpen(HOUSEHOLD)).hasSize(1);
        assertThat(drafts.findOpen(HOUSEHOLD).get(0).periodStart()).isEqualTo(TODAY.plusDays(3));
        assertThat(drafts.findOpen(HOUSEHOLD).get(0).entries()).hasSize(7);
    }

    // --- AC28: mehrere offene Entwürfe -------------------------------------------------------

    @Test
    void severalDrafts_canBeOpenAtTheSameTime() {
        useCase.createDraft(MEMBER, HOUSEHOLD);
        useCase.createDraft(MEMBER, HOUSEHOLD);

        assertThat(drafts.findOpen(HOUSEHOLD)).hasSize(2);
        assertThat(useCase.listDrafts(MEMBER, HOUSEHOLD)).hasSize(2);
    }

    // --- AC30, AC31: das Verwerfen --------------------------------------------------------------

    @Test
    void discard_removesTheDraftFromTheOpenList() {
        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);
        long discardedId = draft.id();

        useCase.discardDraft(MEMBER, HOUSEHOLD, discardedId);

        assertThat(useCase.listDrafts(MEMBER, HOUSEHOLD))
                .extracting(open -> open.id())
                .doesNotContain(discardedId);
    }

    @Test
    void discard_createsANewDraftImmediately() {
        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        useCase.discardDraft(MEMBER, HOUSEHOLD, draft.id());

        assertThat(useCase.listDrafts(MEMBER, HOUSEHOLD)).hasSize(1);
        assertThat(useCase.listDrafts(MEMBER, HOUSEHOLD).get(0).id()).isNotEqualTo(draft.id());
    }

    // --- AC32, AC33: die Freigabe ---------------------------------------------------------------

    @Test
    void release_makesTheDraftTheActivePlan() {
        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        useCase.releaseDraft(MEMBER, HOUSEHOLD, draft.id());

        assertThat(plans.findActive(HOUSEHOLD)).isPresent();
        assertThat(plans.findActive(HOUSEHOLD).get().entries()).hasSize(7);
    }

    @Test
    void release_endsTheOldPlanAndStartsTheNextDay() {
        MealPlan old = plans.save(new MealPlan(null, HOUSEHOLD, de.householdmanager.domain.model.PlanStatus.ACTIVE,
                TODAY.minusDays(6), TODAY, List.of()));
        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        useCase.releaseDraft(MEMBER, HOUSEHOLD, draft.id());

        MealPlan active = plans.findActive(HOUSEHOLD).orElseThrow();
        assertThat(active.periodStart()).isEqualTo(old.periodEnd().plusDays(1));
        assertThat(active.periodEnd()).isEqualTo(old.periodEnd().plusDays(7));
        assertThat(plans.findById(HOUSEHOLD, old.id()).get().status())
                .isEqualTo(de.householdmanager.domain.model.PlanStatus.ENDED);
    }

    // --- AC34: der Tausch ----------------------------------------------------------------------

    @Test
    void swap_exchangesTwoEvenings() {
        givenActivePlan();

        PlanView plan = useCase.getActivePlan(MEMBER, HOUSEHOLD).orElseThrow();
        long first = plan.entries().get(0).id();
        long second = plan.entries().get(1).id();
        String titleFirst = plan.entries().get(0).title();
        String titleSecond = plan.entries().get(1).title();

        PlanView swapped = useCase.swapEvenings(MEMBER, HOUSEHOLD, first, second);

        assertThat(swapped.entries().get(0).title()).isEqualTo(titleSecond);
        assertThat(swapped.entries().get(1).title()).isEqualTo(titleFirst);
    }

    // --- AC35, AC36: der ausgefallene Abend ------------------------------------------------------

    @Test
    void skip_emptiesTheEveningAndKeepsSevenEvenings() {
        givenActivePlan();

        PlanView plan = useCase.getActivePlan(MEMBER, HOUSEHOLD).orElseThrow();
        long second = plan.entries().get(1).id();
        // Die Rezeptkennungen sind eindeutig — die Titel wiederholen sich in den
        // Testdaten, deshalb wird auf den Rezepten geprüft.
        List<Long> recipeIdsBefore = plan.entries().stream().map(PlanEntryView::recipeId).toList();

        PlanView skipped = useCase.skipEvening(MEMBER, HOUSEHOLD, second);

        assertThat(skipped.entries()).hasSize(7);
        // Genau ein Abend trägt kein Gericht — die Folge bleibt geschlossen (AC36).
        assertThat(skipped.entries()).filteredOn(entry -> entry.recipeId() == null).hasSize(1);
        assertThat(skipped.entries()).filteredOn(entry -> entry.recipeId() != null).hasSize(6);
        // Der letzte Abend bleibt leer.
        PlanEntryView last = skipped.entries().get(6);
        assertThat(last.skipped()).isTrue();
        assertThat(last.recipeId()).isNull();
        assertThat(last.servings()).isZero();
        // Die Gerichte der folgenden Abende rücken eine Position nach vorn
        // (AC35): das Gericht des dritten Abends steht nun auf dem zweiten.
        assertThat(skipped.entries().stream().map(PlanEntryView::recipeId).toList())
                .containsExactly(recipeIdsBefore.get(0), recipeIdsBefore.get(2), recipeIdsBefore.get(3),
                        recipeIdsBefore.get(4), recipeIdsBefore.get(5), recipeIdsBefore.get(6), null);
        // Das Gericht des ausgefallenen Abends entfällt: das Rezept kommt
        // danach genau einmal weniger vor, alle übrigen bleiben unberührt.
        long skippedRecipeBefore = recipeIdsBefore.stream()
                .filter(recipeId -> recipeId.equals(recipeIdsBefore.get(1))).count();
        long skippedRecipeAfter = skipped.entries().stream()
                .map(PlanEntryView::recipeId)
                .filter(recipeId -> recipeId != null && recipeId.equals(recipeIdsBefore.get(1))).count();
        assertThat(skippedRecipeAfter).isEqualTo(skippedRecipeBefore - 1);
        // Jeder Abend behält seine Kennung — keine Kennung wird doppelt vergeben.
        assertThat(skipped.entries()).extracting(PlanEntryView::id).doesNotHaveDuplicates();
    }

    // --- AC52: das Gericht ersetzen ---------------------------------------------------------------

    @Test
    void replace_swapsTheDishOfAnEvening() {
        givenActivePlan();

        PlanView plan = useCase.getActivePlan(MEMBER, HOUSEHOLD).orElseThrow();
        long first = plan.entries().get(0).id();

        PlanView replaced = useCase.replaceMeal(MEMBER, HOUSEHOLD, first, 2L, null);

        assertThat(replaced.entries().get(0).recipeId()).isEqualTo(2L);
        assertThat(replaced.entries().get(0).title()).isEqualTo("Lachs mit Kartoffeln");
    }

    // --- AC19: die Portionszahl je Gericht ändern -------------------------------------------

    @Test
    void updateDraftServings_changesTheServingsOfTheEvening() {
        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);
        long entryId = draft.entries().get(0).id();

        DraftView after = useCase.updateDraftServings(MEMBER, HOUSEHOLD, draft.id(), entryId, 6);

        assertThat(after.entries().get(0).servings()).isEqualTo(6);
        // Die Änderung ist gespeichert — der Entwurf trägt sie nach dem Neuladen.
        assertThat(useCase.getDraft(MEMBER, HOUSEHOLD, draft.id()).entries().get(0).servings()).isEqualTo(6);
    }

    // --- AC21: das fehlende Rezept aus dem Entwurf heraus übernehmen -----------------------

    @Test
    void importDraftRecipe_importsTheSourceAndLinksTheRecipeToTheEvening() {
        model.setProposal(proposalWithANewDish("Kartoffelauflauf", "https://example.org/auflauf"));
        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);
        long entryId = draft.entries().get(0).id();
        assertThat(draft.entries().get(0).recipeMissing()).isTrue();
        // Das Rezept zur Quelle ist gelöscht — die Quelle muss gelesen werden.
        recipes.delete(HOUSEHOLD, 1L);

        DraftView after = useCase.importDraftRecipe(MEMBER, HOUSEHOLD, draft.id(), entryId);

        // Das Gericht trägt jetzt ein Rezept — der Abend ist nicht mehr fehlend.
        assertThat(after.entries().get(0).recipeMissing()).isFalse();
        assertThat(after.entries().get(0).recipeId()).isNotNull();
        // Die Quelle des Gerichts wurde abgeholt und als Rezept bestätigt.
        assertThat(recipeUse.proposedUrls()).containsExactly("https://example.org/auflauf");
        assertThat(recipeUse.saved()).extracting(command -> command.sourceUrl())
                .containsExactly("https://example.org/auflauf");
        // Und der Entwurf ist gespeichert: der Zustand überlebt das Neuladen.
        assertThat(useCase.getDraft(MEMBER, HOUSEHOLD, draft.id()).entries().get(0).recipeMissing()).isFalse();
    }

    // --- Issue #45: die Übernahme endet nie mit 503 -----------------------------------------

    @Test
    void importDraftRecipe_linksTheRecipeThatAlreadyExistsForTheSource() {
        model.setProposal(proposalWithANewDish("Kartoffelauflauf", "https://example.org/auflauf"));
        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);
        long entryId = draft.entries().get(0).id();

        DraftView after = useCase.importDraftRecipe(MEMBER, HOUSEHOLD, draft.id(), entryId);

        assertThat(after.entries().get(0).recipeMissing()).isFalse();
        // Das vorhandene Rezept wird verknüpft — kein zweites Rezept, kein Modellaufruf.
        assertThat(after.entries().get(0).recipeId()).isEqualTo(1L);
        assertThat(recipeUse.saved()).isEmpty();
        assertThat(recipeUse.generatedTitles()).isEmpty();
        assertThat(recipeUse.modelCalls()).isZero();
    }

    @Test
    void importDraftRecipe_withoutASource_composesTheRecipeFromTheDishTitle() {
        model.setProposal(proposalWithANewDish("Neues Gericht", null));
        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);
        long entryId = draft.entries().get(0).id();

        DraftView after = useCase.importDraftRecipe(MEMBER, HOUSEHOLD, draft.id(), entryId);

        assertThat(after.entries().get(0).recipeMissing()).isFalse();
        assertThat(after.entries().get(0).recipeId()).isNotNull();
        // Das Rezept entsteht aus dem Gerichtstitel — ohne Quelle.
        assertThat(recipeUse.generatedTitles()).containsExactly("Neues Gericht");
        assertThat(recipeUse.saved()).isEmpty();
        // Genau ein Modellaufruf je Übernahme.
        assertThat(recipeUse.modelCalls()).isEqualTo(1);
    }

    @Test
    void importDraftRecipe_withAnUnreachableSource_composesTheRecipeFromTheDishTitle() {
        model.setProposal(proposalWithANewDish("Kartoffelauflauf", "https://example.org/auflauf"));
        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);
        long entryId = draft.entries().get(0).id();
        recipes.delete(HOUSEHOLD, 1L);
        recipeUse.failProposal(new RecipeImportFailedException("Die Rezeptquelle konnte nicht gelesen werden."));

        DraftView after = useCase.importDraftRecipe(MEMBER, HOUSEHOLD, draft.id(), entryId);

        // Kein 503: die Quelle gilt als „keine Quelle“ — das Rezept entsteht aus dem Titel.
        assertThat(after.entries().get(0).recipeMissing()).isFalse();
        assertThat(recipeUse.generatedTitles()).containsExactly("Kartoffelauflauf");
        assertThat(recipeUse.saved()).isEmpty();
        assertThat(recipeUse.modelCalls()).isEqualTo(1);
    }

    @Test
    void importDraftRecipe_withoutSourceAndWithoutTitle_reportsAFachfehler() {
        MealPlanDraftEntry entry = new MealPlanDraftEntry(null, HOUSEHOLD, 0L, TODAY.plusDays(1), null,
                null, null, 2, 0);
        MealPlanDraft draft = drafts.save(new MealPlanDraft(null, HOUSEHOLD, DraftStatus.OPEN,
                TODAY.plusDays(1), TODAY.plusDays(7), BigDecimal.ZERO, BigDecimal.ZERO,
                List.of(entry), List.of()));

        assertThatThrownBy(() -> useCase.importDraftRecipe(MEMBER, HOUSEHOLD, draft.id(),
                draft.entries().get(0).id()))
                .isInstanceOf(InvalidRecipeException.class)
                .hasMessageContaining("weder eine erreichbare Quelle noch ein Titel");
    }

    @Test
    void importDraftRecipe_whenTheModelFails_reportsTheOutage() {
        model.setProposal(proposalWithANewDish("Neues Gericht", null));
        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);
        long entryId = draft.entries().get(0).id();
        recipeUse.failGeneration(new ModelUnavailableException("Das Modell ist nicht erreichbar."));

        assertThatThrownBy(() -> useCase.importDraftRecipe(MEMBER, HOUSEHOLD, draft.id(), entryId))
                .isInstanceOf(ModelUnavailableException.class);
    }

    // --- Issue #45: der Entwurf trägt nur eine Quelle des Haushalts -------------------------

    @Test
    void createDraft_keepsTheSourceOfARecipeOfTheHousehold() {
        model.setProposal(proposalWithANewDish("Kartoffelauflauf", "https://example.org/auflauf"));

        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        // Die Quelle gehört zu einem Rezept des Haushalts — sie bleibt im Entwurf.
        assertThat(draft.entries().get(0).sourceUrl()).isEqualTo("https://example.org/auflauf");
    }

    @Test
    void createDraft_dropsAnInventedSourceUrl() {
        model.setProposal(proposalWithANewDish("Neues Gericht", "https://chefkoch.de/erfunden-4711"));

        DraftView draft = useCase.createDraft(MEMBER, HOUSEHOLD);

        // Die erfundene Adresse gehört zu keinem Rezept des Haushalts.
        assertThat(draft.entries().get(0).sourceUrl()).isNull();
    }

    // --- Hilfen ---------------------------------------------------------------------------------

    /** Ein aktiver Plan mit sieben Abenden (fünfmal Auflauf, zweimal Lachs). */
    private void givenActivePlan() {
        List<de.householdmanager.domain.model.MealPlanEntry> entries = new java.util.ArrayList<>();
        long[] dishIds = {1L, 2L, 1L, 1L, 2L, 1L, 1L};
        for (int position = 0; position < dishIds.length; position++) {
            entries.add(new de.householdmanager.domain.model.MealPlanEntry(null, HOUSEHOLD, 0L,
                    TODAY.plusDays(position), dishIds[position], 2, position));
        }
        plans.save(new MealPlan(null, HOUSEHOLD, de.householdmanager.domain.model.PlanStatus.ACTIVE,
                TODAY, TODAY.plusDays(6), entries));
    }

    private void givenRecipes() {
        recipes.save(new Recipe(1L, HOUSEHOLD, "https://example.org/auflauf", "Kartoffelauflauf", 4, 30, 75,
                null, List.of(
                        new RecipeIngredient(11L, 1L, "Kartoffeln", new BigDecimal("1.5"), "kg", null,
                                new BigDecimal("2.49"), RecipeCategory.PRODUCE, 0),
                        new RecipeIngredient(12L, 1L, "Eier", new BigDecimal("2"), "St", null,
                                new BigDecimal("1.00"), RecipeCategory.DAIRY_EGGS, 1)),
                List.of(), FIXED_NOW));
        recipes.save(new Recipe(2L, HOUSEHOLD, "https://example.org/lachs", "Lachs mit Kartoffeln", 2, 20, 40,
                null, List.of(
                        new RecipeIngredient(21L, 2L, "Lachs", new BigDecimal("400"), "g", null,
                                new BigDecimal("8.00"), RecipeCategory.SEAFOOD, 0)),
                List.of(), FIXED_NOW));
        recipes.save(new Recipe(3L, HOUSEHOLD, "https://example.org/schnitzel", "Schnitzel", 2, 40, 60,
                null, List.of(
                        new RecipeIngredient(31L, 3L, "Schweinebraten", new BigDecimal("500"), "g", null,
                                new BigDecimal("5.00"), RecipeCategory.MEAT, 0)),
                List.of(), FIXED_NOW));
    }

    /** Sieben Gerichte — je Abend eines. */
    private List<ProposedMeal> sevenMeals(Long... recipeIds) {
        List<ProposedMeal> meals = new java.util.ArrayList<>();
        for (Long recipeId : recipeIds) {
            meals.add(new ProposedMeal("Kartoffelauflauf", recipeId, null, 2));
        }
        return meals;
    }

    /** Sieben Gerichte: vorne ein neues Gericht (ohne Rezept), dahinter der Bestand. */
    private List<ProposedMeal> proposalWithANewDish(String title, String sourceUrl) {
        List<ProposedMeal> meals = new ArrayList<>();
        meals.add(new ProposedMeal(title, null, sourceUrl, 2));
        for (int position = 1; position < 7; position++) {
            meals.add(new ProposedMeal("Kartoffelauflauf", 1L, null, 2));
        }
        return meals;
    }
}
