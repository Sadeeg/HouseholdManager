package de.householdmanager.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.householdmanager.application.port.in.MembershipUseCase;
import de.householdmanager.application.port.in.MembershipUseCase.MemberView;
import de.householdmanager.application.port.in.RecipeUseCase.ImportProposalView;
import de.householdmanager.application.port.in.RecipeUseCase.IngredientCommand;
import de.householdmanager.application.port.in.RecipeUseCase.IngredientView;
import de.householdmanager.application.port.in.RecipeUseCase.IngredientProposalView;
import de.householdmanager.application.port.in.RecipeUseCase.NoteView;
import de.householdmanager.application.port.in.RecipeUseCase.RecipeCommand;
import de.householdmanager.application.port.in.RecipeUseCase.RecipeSummaryView;
import de.householdmanager.application.port.in.RecipeUseCase.RecipeView;
import de.householdmanager.application.port.out.PlanningModel;
import de.householdmanager.application.port.out.PlanningModel.PlanProposal;
import de.householdmanager.application.port.out.PlanningModel.PlanRequest;
import de.householdmanager.application.port.out.PlanningModel.ProposedIngredient;
import de.householdmanager.application.port.out.PlanningModel.RecipeExtractionRequest;
import de.householdmanager.application.port.out.PlanningModel.RecipeProposal;
import de.householdmanager.application.port.out.RecipeRepository;
import de.householdmanager.application.port.out.RecipeSourceFeed;
import de.householdmanager.domain.model.DuplicateRecipeSourceException;
import de.householdmanager.domain.model.InvalidRecipeException;
import de.householdmanager.domain.model.MembershipRequiredException;
import de.householdmanager.domain.model.ModelUnavailableException;
import de.householdmanager.domain.model.Recipe;
import de.householdmanager.domain.model.RecipeCategory;
import de.householdmanager.domain.model.RecipeImportFailedException;
import de.householdmanager.domain.model.RecipeInUseException;
import de.householdmanager.domain.model.RecipeIngredient;
import de.householdmanager.domain.model.RecipeNotFoundException;
import de.householdmanager.domain.model.RecipeNote;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Test des Use Cases gegen ausgehende Ports — ohne Spring, ohne Datenbank.
 *
 * <p>Belegt AC2 (der Vorschlag nennt alle Angaben), AC3 (erst die
 * Bestätigung ergibt ein Rezept), AC4 (Quell-URL und Basisportionenzahl),
 * AC7 (ein Fehler speichert nichts) und AC8 (dieselbe Quelle zweimal).
 */
class RecipeUseCaseImplTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:15:30Z");
    private static final long HOUSEHOLD = 1L;
    private static final String MEMBER = "alice";
    private static final String SOURCE_URL = "https://chef.example/pasta";

    private InMemoryRecipes recipes;
    private StubSourceFeed source;
    private StubModel model;
    private RecipeUseCaseImpl useCase;

    @BeforeEach
    void setUp() {
        recipes = new InMemoryRecipes();
        source = new StubSourceFeed();
        model = new StubModel();
        useCase = new RecipeUseCaseImpl(
                recipes, new StubMembership(MEMBER), source, model, new RecipeWriter(recipes),
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
    }

    // --- AC2: der Vorschlag nennt alle Angaben -------------------------------------

    @Test
    void proposeImport_namesIngredientsAmountsTimesCategoriesPricesAndHints() {
        givenTheModelProposes("Carbonara", 4, 20, 45,
                new ProposedIngredient("Spaghetti", new BigDecimal("500"), "g", null,
                        new BigDecimal("2.50"), RecipeCategory.GROCERIES),
                new ProposedIngredient("Pancetta", new BigDecimal("200"), "g", "in Scheiben",
                        new BigDecimal("4.00"), RecipeCategory.MEAT));

        ImportProposalView proposal = useCase.proposeImport(MEMBER, HOUSEHOLD, SOURCE_URL);

        assertThat(proposal.title()).isEqualTo("Carbonara");
        assertThat(proposal.baseServings()).isEqualTo(4);
        assertThat(proposal.activeMinutes()).isEqualTo(20);
        assertThat(proposal.totalMinutes()).isEqualTo(45);
        assertThat(proposal.sourceHint()).isEqualTo("Mit Guanciale");
        assertThat(proposal.hints()).containsExactly("Scharf anbraten");
        assertThat(proposal.ingredients()).hasSize(2);
        IngredientProposalView first = proposal.ingredients().get(0);
        assertThat(first.name()).isEqualTo("Spaghetti");
        assertThat(first.amount()).isEqualByComparingTo("500");
        assertThat(first.unit()).isEqualTo("g");
        assertThat(first.price()).isEqualByComparingTo("2.50");
        assertThat(first.category()).isEqualTo(RecipeCategory.GROCERIES);
        assertThat(proposal.ingredients().get(1).note()).isEqualTo("in Scheiben");
        assertThat(proposal.ingredients().get(1).category()).isEqualTo(RecipeCategory.MEAT);
    }

    @Test
    void proposeImport_readsTheSourceAndGivesItsTextToTheModel() {
        givenTheModelProposes("Carbonara", 4, 20, 45);

        useCase.proposeImport(MEMBER, HOUSEHOLD, SOURCE_URL);

        assertThat(source.lastUrl).isEqualTo(SOURCE_URL);
        assertThat(model.lastRequest.sourceUrl()).isEqualTo(SOURCE_URL);
        assertThat(model.lastRequest.sourceText()).isEqualTo("Der Quelltext der Seite");
    }

    // --- AC3: erst die Bestätigung ergibt ein Rezept -------------------------------

    @Test
    void proposeImport_savesNothing() {
        givenTheModelProposes("Carbonara", 4, 20, 45);

        useCase.proposeImport(MEMBER, HOUSEHOLD, SOURCE_URL);

        assertThat(recipes.saved).isEmpty();
    }

    @Test
    void saveRecipe_savesExactlyOneRecipe() {
        RecipeView saved = useCase.saveRecipe(MEMBER, HOUSEHOLD, command());

        assertThat(recipes.saved).hasSize(1);
        assertThat(saved.id()).isNotNull();
        assertThat(saved.title()).isEqualTo("Carbonara");
        assertThat(saved.ingredients()).hasSize(1);
        assertThat(saved.ingredients().get(0).name()).isEqualTo("Spaghetti");
    }

    @Test
    void saveRecipe_withoutConfirmedTitle_isRejected() {
        RecipeCommand withoutTitle = new RecipeCommand(SOURCE_URL, "   ", 4, 20, 45, null,
                List.of(), List.of());

        assertThatThrownBy(() -> useCase.saveRecipe(MEMBER, HOUSEHOLD, withoutTitle))
                .isInstanceOf(InvalidRecipeException.class);
        assertThat(recipes.saved).isEmpty();
    }

    @Test
    void saveRecipe_withoutIngredientName_isRejected() {
        RecipeCommand withoutName = new RecipeCommand(SOURCE_URL, "Carbonara", 4, 20, 45, null,
                List.of(new IngredientCommand("  ", BigDecimal.ONE, "g", null, null,
                        RecipeCategory.PRODUCE)), List.of());

        assertThatThrownBy(() -> useCase.saveRecipe(MEMBER, HOUSEHOLD, withoutName))
                .isInstanceOf(InvalidRecipeException.class);
        assertThat(recipes.saved).isEmpty();
    }

    // --- K2: die bestätigten Werte weichen vom Vorschlag des Modells ab ------------

    @Test
    void saveRecipe_savesTheConfirmedValuesInsteadOfTheProposal() {
        givenTheModelProposes("Carbonara", 4, 20, 45,
                new ProposedIngredient("Spaghetti", new BigDecimal("500"), "g", null,
                        new BigDecimal("2.50"), RecipeCategory.GROCERIES));

        // Der Vorschlag nennt 500 g zu 2,50 — bestätigt werden korrigierte Werte.
        RecipeCommand corrected = new RecipeCommand(SOURCE_URL, "Carbonara nach Oma", 6, 25, 60, null,
                List.of(new IngredientCommand("Spaghetti", new BigDecimal("750"), "g", "nach Packung",
                        new BigDecimal("3.90"), RecipeCategory.GROCERIES)),
                List.of());

        RecipeView saved = useCase.saveRecipe(MEMBER, HOUSEHOLD, corrected);

        assertThat(saved.title()).isEqualTo("Carbonara nach Oma");
        assertThat(saved.baseServings()).isEqualTo(6);
        assertThat(saved.activeMinutes()).isEqualTo(25);
        assertThat(saved.totalMinutes()).isEqualTo(60);
        assertThat(saved.ingredients()).hasSize(1);
        IngredientView ingredient = saved.ingredients().get(0);
        assertThat(ingredient.name()).isEqualTo("Spaghetti");
        assertThat(ingredient.amount()).isEqualByComparingTo("750");
        assertThat(ingredient.unit()).isEqualTo("g");
        assertThat(ingredient.note()).isEqualTo("nach Packung");
        assertThat(ingredient.price()).isEqualByComparingTo("3.90");
        // Der Bestand trägt die bestätigten Werte, nicht die des Vorschlags.
        Recipe stored = recipes.saved.get(0);
        assertThat(stored.title()).isEqualTo("Carbonara nach Oma");
        assertThat(stored.ingredients().get(0).amount()).isEqualByComparingTo("750");
        assertThat(stored.ingredients().get(0).price()).isEqualByComparingTo("3.90");
    }

    // --- AC2: die Quelle muss eine Webseite sein --------------------------------------

    @Test
    void proposeImport_withAForeignScheme_isRejectedAndSavesNothing() {
        assertThatThrownBy(() -> useCase.proposeImport(MEMBER, HOUSEHOLD, "file:///etc/passwd"))
                .isInstanceOf(InvalidRecipeException.class)
                .hasMessageContaining("http://");
        assertThat(recipes.saved).isEmpty();
    }

    @Test
    void proposeImport_withoutASourceUrl_isRejectedAndSavesNothing() {
        assertThatThrownBy(() -> useCase.proposeImport(MEMBER, HOUSEHOLD, "   "))
                .isInstanceOf(InvalidRecipeException.class);
        assertThat(recipes.saved).isEmpty();
    }

    // --- AC4: Quell-URL und Basisportionenzahl ---------------------------------------

    @Test
    void saveRecipe_carriesSourceUrlAndBaseServings() {
        RecipeView saved = useCase.saveRecipe(MEMBER, HOUSEHOLD, command());

        assertThat(saved.sourceUrl()).isEqualTo(SOURCE_URL);
        assertThat(saved.baseServings()).isEqualTo(4);
    }

    // --- AC8: dieselbe Quelle nur einmal --------------------------------------------

    @Test
    void proposeImport_withAKnownSourceUrl_reportsTheDuplicate() {
        recipes.given(knownRecipe());

        assertThatThrownBy(() -> useCase.proposeImport(MEMBER, HOUSEHOLD, SOURCE_URL))
                .isInstanceOf(DuplicateRecipeSourceException.class);
        assertThat(recipes.saved).isEmpty();
    }

    @Test
    void saveRecipe_withAKnownSourceUrl_reportsTheDuplicate() {
        recipes.given(knownRecipe());

        assertThatThrownBy(() -> useCase.saveRecipe(MEMBER, HOUSEHOLD, command()))
                .isInstanceOf(DuplicateRecipeSourceException.class);
        assertThat(recipes.saved).isEmpty();
    }

    // --- AC7: ein Fehler speichert nichts -------------------------------------------

    @Test
    void proposeImport_whenTheSourceFails_savesNothing() {
        source.failure = new RecipeImportFailedException(
                "Die Rezeptquelle konnte nicht gelesen werden.");

        assertThatThrownBy(() -> useCase.proposeImport(MEMBER, HOUSEHOLD, SOURCE_URL))
                .isInstanceOf(RecipeImportFailedException.class)
                .hasMessageNotContaining(SOURCE_URL);
        assertThat(recipes.saved).isEmpty();
    }

    @Test
    void proposeImport_withoutModelAccess_savesNothing() {
        model.unavailable = true;

        assertThatThrownBy(() -> useCase.proposeImport(MEMBER, HOUSEHOLD, SOURCE_URL))
                .isInstanceOf(ModelUnavailableException.class);
        assertThat(recipes.saved).isEmpty();
    }

    // --- Issue #45: das Rezept aus dem Gerichtstitel erzeugen ------------------------

    @Test
    void importGeneratedRecipe_composesTheRecipeFromTheDishTitle() {
        model.composition = new RecipeProposal("Kartoffelauflauf", 4, 30, 75, "Aus dem eigenen Ofen",
                List.of(new ProposedIngredient("Kartoffeln", new BigDecimal("1.5"), "kg", null,
                        new BigDecimal("2.49"), RecipeCategory.PRODUCE),
                        new ProposedIngredient("Eier", new BigDecimal("2"), "St", null,
                                new BigDecimal("1.00"), RecipeCategory.DAIRY_EGGS)),
                List.of("Würzen nicht vergessen"));

        RecipeView saved = useCase.importGeneratedRecipe(MEMBER, HOUSEHOLD, "Kartoffelauflauf");

        assertThat(model.lastDishTitle).isEqualTo("Kartoffelauflauf");
        assertThat(saved.title()).isEqualTo("Kartoffelauflauf");
        assertThat(saved.baseServings()).isEqualTo(4);
        assertThat(saved.activeMinutes()).isEqualTo(30);
        assertThat(saved.totalMinutes()).isEqualTo(75);
        assertThat(saved.ingredients()).hasSize(2);
        IngredientView first = saved.ingredients().get(0);
        assertThat(first.name()).isEqualTo("Kartoffeln");
        assertThat(first.amount()).isEqualByComparingTo("1.5");
        assertThat(first.unit()).isEqualTo("kg");
        assertThat(first.price()).isEqualByComparingTo("2.49");
        assertThat(first.category()).isEqualTo(RecipeCategory.PRODUCE);
    }

    @Test
    void importGeneratedRecipe_savesTheRecipeWithoutASourceUrl() {
        model.composition = new RecipeProposal("Kartoffelauflauf", 4, 30, 75, null,
                List.of(new ProposedIngredient("Kartoffeln", new BigDecimal("1.5"), "kg", null,
                        new BigDecimal("2.49"), RecipeCategory.PRODUCE)), List.of());

        useCase.importGeneratedRecipe(MEMBER, HOUSEHOLD, "Kartoffelauflauf");

        assertThat(recipes.saved).hasSize(1);
        assertThat(recipes.saved.get(0).sourceUrl()).isNull();
    }

    @Test
    void importGeneratedRecipe_withoutADishTitle_isRejectedAndSavesNothing() {
        model.composition = new RecipeProposal("Kartoffelauflauf", 4, 30, 75, null,
                List.of(new ProposedIngredient("Kartoffeln", new BigDecimal("1.5"), "kg", null,
                        new BigDecimal("2.49"), RecipeCategory.PRODUCE)), List.of());

        assertThatThrownBy(() -> useCase.importGeneratedRecipe(MEMBER, HOUSEHOLD, "   "))
                .isInstanceOf(InvalidRecipeException.class)
                .hasMessageContaining("Gerichtstitel");
        assertThat(recipes.saved).isEmpty();
    }

    @Test
    void importGeneratedRecipe_withoutModelAccess_savesNothing() {
        model.unavailable = true;

        assertThatThrownBy(() -> useCase.importGeneratedRecipe(MEMBER, HOUSEHOLD, "Kartoffelauflauf"))
                .isInstanceOf(ModelUnavailableException.class);
        assertThat(recipes.saved).isEmpty();
    }

    @Test
    void importGeneratedRecipe_withAnUnusableAnswer_savesNothing() {
        model.composition = new RecipeProposal("Kartoffelauflauf", 4, 30, 75, null, List.of(), List.of());

        assertThatThrownBy(() -> useCase.importGeneratedRecipe(MEMBER, HOUSEHOLD, "Kartoffelauflauf"))
                .isInstanceOf(ModelUnavailableException.class);
        assertThat(recipes.saved).isEmpty();
    }

    // --- Issue #45: die manuelle Übernahme verlangt die Quelle weiterhin --------------

    @Test
    void saveRecipe_withoutASourceUrl_isRejected() {
        RecipeCommand withoutSource = new RecipeCommand("  ", "Carbonara", 4, 20, 45, null,
                List.of(), List.of());

        assertThatThrownBy(() -> useCase.saveRecipe(MEMBER, HOUSEHOLD, withoutSource))
                .isInstanceOf(InvalidRecipeException.class);
        assertThat(recipes.saved).isEmpty();
    }

    // --- Suchen und Ansehen (AC6) -----------------------------------------------------

    @Test
    void listRecipes_filtersBySearchTermAndCategory() {
        givenARecipe("Carbonara", RecipeCategory.GROCERIES);
        givenARecipe("Bolognese", RecipeCategory.MEAT);

        List<RecipeSummaryView> byTitle = useCase.listRecipes(MEMBER, HOUSEHOLD, "bolo", null);
        List<RecipeSummaryView> byCategory = useCase.listRecipes(MEMBER, HOUSEHOLD, null,
                RecipeCategory.MEAT);

        assertThat(byTitle).hasSize(1);
        assertThat(byTitle.get(0).title()).isEqualTo("Bolognese");
        assertThat(byCategory).hasSize(1);
        assertThat(byCategory.get(0).title()).isEqualTo("Bolognese");
    }

    @Test
    void listRecipes_findsARecipeByItsIngredientName() {
        givenARecipe("Carbonara", RecipeCategory.GROCERIES);

        List<RecipeSummaryView> found = useCase.listRecipes(MEMBER, HOUSEHOLD, "spaghetti", null);

        assertThat(found).hasSize(1);
        assertThat(found.get(0).title()).isEqualTo("Carbonara");
    }

    @Test
    void listRecipes_withNoMatch_isEmpty() {
        givenARecipe("Carbonara", RecipeCategory.GROCERIES);

        assertThat(useCase.listRecipes(MEMBER, HOUSEHOLD, "gibtsnicht", null)).isEmpty();
    }

    @Test
    void getRecipe_ofAnotherHousehold_isNotFound() {
        givenARecipe("Carbonara", RecipeCategory.GROCERIES);

        assertThatThrownBy(() -> useCase.getRecipe(MEMBER, 99L, 1L))
                .isInstanceOf(RecipeNotFoundException.class);
    }

    // --- Notizen ----------------------------------------------------------------------

    @Test
    void addNote_savesTheNoteToTheRecipe() {
        givenARecipe("Carbonara", RecipeCategory.GROCERIES);

        NoteView note = useCase.addNote(MEMBER, HOUSEHOLD, 1L, "  Mehr Parmesan  ");

        assertThat(note.text()).isEqualTo("Mehr Parmesan");
        assertThat(note.id()).isNotNull();
    }

    @Test
    void addNote_withoutText_isRejected() {
        givenARecipe("Carbonara", RecipeCategory.GROCERIES);

        assertThatThrownBy(() -> useCase.addNote(MEMBER, HOUSEHOLD, 1L, "  "))
                .isInstanceOf(InvalidRecipeException.class);
    }

    // --- AC51: das Löschen ist gesperrt -----------------------------------------------

    @Test
    void deleteRecipe_whenTheRecipeIsUsedInAPlan_isBlocked() {
        givenARecipe("Carbonara", RecipeCategory.GROCERIES);
        recipes.usedInPlan = true;

        assertThatThrownBy(() -> useCase.deleteRecipe(MEMBER, HOUSEHOLD, 1L))
                .isInstanceOf(RecipeInUseException.class);
        assertThat(recipes.deleted).isEmpty();
    }

    @Test
    void deleteRecipe_whenTheRecipeIsUnused_deletesItWithItsNotes() {
        givenARecipe("Carbonara", RecipeCategory.GROCERIES);
        recipes.givenNote(1L, 1L, "Mehr Parmesan");

        useCase.deleteRecipe(MEMBER, HOUSEHOLD, 1L);

        assertThat(recipes.deleted).containsExactly(1L);
    }

    // --- Mitgliedschaft ---------------------------------------------------------------

    @Test
    void listRecipes_withoutMembership_isForbidden() {
        assertThatThrownBy(() -> useCase.listRecipes("zoe", HOUSEHOLD, null, null))
                .isInstanceOf(MembershipRequiredException.class);
    }

    // --- Hilfen ------------------------------------------------------------------------

    private void givenTheModelProposes(String title, int baseServings, int activeMinutes,
                                        int totalMinutes, ProposedIngredient... ingredients) {
        model.proposal = new RecipeProposal(title, baseServings, activeMinutes, totalMinutes,
                "Mit Guanciale", List.of(ingredients), List.of("Scharf anbraten"));
    }

    private void givenARecipe(String title, RecipeCategory category) {
        recipes.given(new Recipe((long) recipes.stored.size() + 1, HOUSEHOLD,
                "https://chef.example/" + title, title, 4, 20, 45, null,
                List.of(new RecipeIngredient(null, null, "Spaghetti",
                        new BigDecimal("500"), "g", null, new BigDecimal("2.50"), category, 0)),
                List.of(), FIXED_NOW));
    }

    /** Ein bereits gespeichertes Rezept mit derselben Quelle. */
    private Recipe knownRecipe() {
        return new Recipe(7L, HOUSEHOLD, SOURCE_URL, "Carbonara", 4, 20, 45, null,
                List.of(), List.of(), FIXED_NOW);
    }

    private RecipeCommand command() {
        return new RecipeCommand(SOURCE_URL, "Carbonara", 4, 20, 45, "Mit Guanciale",
                List.of(new IngredientCommand("Spaghetti", new BigDecimal("500"), "g", null,
                        new BigDecimal("2.50"), RecipeCategory.GROCERIES)),
                List.of("Mehr Parmesan"));
    }

    /** Der Rezeptbestand als In-Memory-Fake. */
    private static final class InMemoryRecipes implements RecipeRepository {

        private final List<Recipe> stored = new ArrayList<>();
        private final List<Recipe> saved = new ArrayList<>();
        private final List<Long> deleted = new ArrayList<>();
        private final List<RecipeNote> notes = new ArrayList<>();
        private boolean usedInPlan;

        void given(Recipe recipe) {
            stored.add(recipe);
        }

        void givenNote(long recipeId, long id, String text) {
            notes.add(new RecipeNote(id, recipeId, text, FIXED_NOW));
        }

        @Override
        public Optional<Recipe> findById(long householdId, long recipeId) {
            return stored.stream()
                    .filter(recipe -> recipe.householdId() == householdId && recipe.id() == recipeId)
                    .findFirst();
        }

        @Override
        public List<Recipe> findByHousehold(long householdId) {
            return stored.stream().filter(recipe -> recipe.householdId() == householdId).toList();
        }

        @Override
        public boolean existsBySourceUrl(long householdId, String sourceUrl) {
            return stored.stream()
                    .anyMatch(recipe -> recipe.householdId() == householdId
                            && java.util.Objects.equals(recipe.sourceUrl(), sourceUrl));
        }

        @Override
        public Optional<Recipe> findBySourceUrl(long householdId, String sourceUrl) {
            return stored.stream()
                    .filter(recipe -> recipe.householdId() == householdId
                            && java.util.Objects.equals(recipe.sourceUrl(), sourceUrl))
                    .findFirst();
        }

        @Override
        public boolean isUsedInActivePlanOrOpenDraft(long householdId, long recipeId) {
            return usedInPlan;
        }

        @Override
        public Recipe save(Recipe recipe) {
            Recipe stored = recipe.id() == null
                    ? new Recipe((long) saved.size() + 1, recipe.householdId(),
                            recipe.sourceUrl(), recipe.title(), recipe.baseServings(),
                            recipe.activeMinutes(), recipe.totalMinutes(), recipe.sourceHint(),
                            recipe.ingredients(), recipe.notes(), recipe.createdAt())
                    : recipe;
            saved.add(stored);
            return stored;
        }

        @Override
        public void delete(long householdId, long recipeId) {
            deleted.add(recipeId);
        }

        @Override
        public RecipeNote addNote(long householdId, long recipeId, String text, Instant createdAt) {
            RecipeNote note = new RecipeNote((long) notes.size() + 1, recipeId, text, createdAt);
            notes.add(note);
            return note;
        }
    }

    /** Die Quelle als Fake: sie liefert Text oder meldet einen Ausfall. */
    private static final class StubSourceFeed implements RecipeSourceFeed {

        private String lastUrl;
        private RuntimeException failure;

        @Override
        public SourcePage fetch(String url) {
            lastUrl = url;
            if (failure != null) {
                throw failure;
            }
            return new SourcePage(url, "Carbonara", "Der Quelltext der Seite");
        }
    }

    /** Das Modell als Fake: es schlägt etwas vor oder ist nicht erreichbar. */
    private static final class StubModel implements PlanningModel {

        private RecipeProposal proposal;
        private RecipeExtractionRequest lastRequest;
        private RecipeProposal composition;
        private String lastDishTitle;
        private boolean unavailable;

        @Override
        public RecipeProposal proposeRecipe(RecipeExtractionRequest request) {
            lastRequest = request;
            if (unavailable) {
                throw new ModelUnavailableException("Das Modell ist nicht erreichbar.");
            }
            return proposal;
        }

        @Override
        public RecipeProposal composeRecipe(String dishTitle) {
            lastDishTitle = dishTitle;
            if (unavailable) {
                throw new ModelUnavailableException("Das Modell ist nicht erreichbar.");
            }
            return composition;
        }

        @Override
        public PlanProposal proposePlan(PlanRequest request) {
            throw new UnsupportedOperationException("Phase 2");
        }
    }

    /** Die Mitgliedschaft als Fake: nur die genannten Personen sind Mitglieder. */
    private static final class StubMembership implements MembershipUseCase {

        private final String member;

        StubMembership(String member) {
            this.member = member;
        }

        @Override
        public void requireMembership(long householdId, String userId) {
            if (!member.equals(userId)) {
                throw new MembershipRequiredException(
                        "Diese Person ist kein ernanntes Mitglied des Haushalts.");
            }
        }

        @Override
        public boolean isMember(long householdId, String userId) {
            return member.equals(userId);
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
            throw new UnsupportedOperationException();
        }

        @Override
        public void removeMember(String currentUserId, long householdId, String userId) {
            throw new UnsupportedOperationException();
        }
    }
}
