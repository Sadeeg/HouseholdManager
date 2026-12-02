package de.householdmanager.application.usecase;

import de.householdmanager.application.port.in.MembershipUseCase;
import de.householdmanager.application.port.in.RecipeUseCase;
import de.householdmanager.application.port.out.PlanningModel;
import de.householdmanager.application.port.out.PlanningModel.RecipeProposal;
import de.householdmanager.application.port.out.PlanningModel.RecipeExtractionRequest;
import de.householdmanager.application.port.out.RecipeRepository;
import de.householdmanager.application.port.out.RecipeSourceFeed;
import de.householdmanager.domain.model.DuplicateRecipeSourceException;
import de.householdmanager.domain.model.InvalidRecipeException;
import de.householdmanager.domain.model.ModelUnavailableException;
import de.householdmanager.domain.model.Recipe;
import de.householdmanager.domain.model.RecipeCategory;
import de.householdmanager.domain.model.RecipeInUseException;
import de.householdmanager.domain.model.RecipeIngredient;
import de.householdmanager.domain.model.RecipeNotFoundException;
import de.householdmanager.domain.model.RecipeNote;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use Case „Rezeptbestand verwalten" — Transaktionsgrenze der Rezepte.
 *
 * <p>Orchestriert: Mitgliedschaft prüfen, Quelle lesen, Modell fragen,
 * bestätigte Angaben speichern. Die Fachgrenzen selbst wachen im Fachmodell
 * ({@link Recipe}).
 *
 * <p>Der Import ist zweistufig und genau das ist der Kern von AC3: der
 * Vorschlag ({@link #proposeImport}) speichert nichts, erst die bestätigten
 * Angaben ({@link #saveRecipe}) ergeben ein Rezept. Quellen- und
 * Modellaufruf liegen vor der schreibenden Transaktion — ein langer
 * Modellaufruf darf keine Datenbanktransaktion offen halten.
 *
 * <p>Der Quelltext und die Modellantwort erscheinen nie in der Antwort: der
 * Vorschlag trägt nur die ausgewerteten Angaben.
 *
 * <p>Fehlt eine erreichbare Quelle, entsteht das Rezept aus dem Gerichtstitel
 * ({@link #importGeneratedRecipe}) — es trägt dann keine Quell-URL (Issue #45).
 */
@Service
@RequiredArgsConstructor
public class RecipeUseCaseImpl implements RecipeUseCase {

    /** Nur http und https — eine Quelle ist eine Webseite. */
    private static final List<String> ALLOWED_SCHEMES = List.of("http", "https");

    /** Die Portionszahl, wenn das Modell keine nennt (Issue #45). */
    private static final int DEFAULT_BASE_SERVINGS = 2;

    private final RecipeRepository recipeRepository;
    private final MembershipUseCase membershipUseCase;
    private final RecipeSourceFeed recipeSourceFeed;
    private final PlanningModel planningModel;
    private final RecipeWriter recipeWriter;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<RecipeSummaryView> listRecipes(String userId, long householdId, String query, RecipeCategory category) {
        membershipUseCase.requireMembership(householdId, userId);
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return recipeRepository.findByHousehold(householdId).stream()
                .filter(recipe -> matches(recipe, needle, category))
                .map(this::toSummary)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public RecipeView getRecipe(String userId, long householdId, long recipeId) {
        membershipUseCase.requireMembership(householdId, userId);
        return toView(requireRecipe(householdId, recipeId));
    }

    /**
     * Quelle holen, Modell fragen, Vorschlag zurückgeben — nichts speichern
     * (AC2, AC3, AC7).
     *
     * <p><strong>Keine</strong> Transaktion: der Abruf der Quelle und der
     * Modellaufruf dürfen keine Datenbankverbindung offen halten. Eine
     * schreibende Transaktion wäre hier ohnehin falsch — es wird nichts
     * gespeichert.
     */
    @Override
    public ImportProposalView proposeImport(String userId, long householdId, String sourceUrl) {
        membershipUseCase.requireMembership(householdId, userId);
        String url = validatedSourceUrl(sourceUrl);
        if (recipeRepository.existsBySourceUrl(householdId, url)) {
            throw new DuplicateRecipeSourceException(
                    "Zu dieser Quelle gibt es im Haushalt bereits ein Rezept.");
        }
        RecipeSourceFeed.SourcePage page = recipeSourceFeed.fetch(url);
        RecipeProposal proposal = planningModel.proposeRecipe(
                new RecipeExtractionRequest(url, page.text()));
        return toProposal(url, proposal);
    }

    @Override
    @Transactional
    public RecipeView saveRecipe(String userId, long householdId, RecipeCommand command) {
        membershipUseCase.requireMembership(householdId, userId);
        String url = validatedSourceUrl(command.sourceUrl());
        if (recipeRepository.existsBySourceUrl(householdId, url)) {
            throw new DuplicateRecipeSourceException(
                    "Zu dieser Quelle gibt es im Haushalt bereits ein Rezept.");
        }
        Instant now = Instant.now(clock);
        List<RecipeIngredient> ingredients = new ArrayList<>();
        List<IngredientCommand> commands = command.ingredients() == null ? List.of() : command.ingredients();
        for (int position = 0; position < commands.size(); position++) {
            ingredients.add(toIngredient(commands.get(position), position));
        }
        List<RecipeNote> notes = new ArrayList<>();
        List<String> noteTexts = command.notes() == null ? List.of() : command.notes();
        for (String text : noteTexts) {
            if (text != null && !text.isBlank()) {
                notes.add(new RecipeNote(null, null, text.trim(), now));
            }
        }
        Recipe recipe = new Recipe(null, householdId, url, trimmedTitle(command.title()),
                command.baseServings(), command.activeMinutes(), command.totalMinutes(),
                blankToNull(command.sourceHint()), ingredients, notes, now);
        recipe.validate();
        return toView(recipeWriter.save(recipe));
    }

    /**
     * Erzeugt das Rezept aus dem Gerichtstitel und speichert es — ohne
     * Quell-URL (Issue #45).
     *
     * <p>Das ist der Weg, wenn keine erreichbare Quelle vorliegt: das Modell
     * erfindet die Zutaten zum Gericht. Genau ein Modellaufruf entsteht, und
     * er liegt vor der schreibenden Transaktion — das Schreiben übernimmt
     * {@link RecipeWriter}.
     *
     * <p>Ein Modell ohne verwertbare Angaben ist ein Ausfall (503), kein
     * fachlich leeres Rezept: es wird nichts gespeichert.
     */
    @Override
    public RecipeView importGeneratedRecipe(String userId, long householdId, String dishTitle) {
        membershipUseCase.requireMembership(householdId, userId);
        String title = trimmedTitle(dishTitle);
        if (title.isEmpty()) {
            throw new InvalidRecipeException(
                    "Für das Rezept fehlt der Gerichtstitel — es kann nichts erzeugt werden.");
        }
        RecipeProposal proposal = planningModel.composeRecipe(title);
        return toView(recipeWriter.save(generatedRecipe(householdId, proposal)));
    }

    /**
     * Das Löschen ist gesperrt, solange das Rezept in einem aktiven Plan
     * oder in einem offenen Entwurf vorkommt (AC51). Die Notizen am Rezept
     * werden mit ihm gelöscht — das ist eine Eigenschaft der Löschung, keine
     * eigene Regel.
     */
    @Override
    @Transactional
    public void deleteRecipe(String userId, long householdId, long recipeId) {
        membershipUseCase.requireMembership(householdId, userId);
        requireRecipe(householdId, recipeId);
        if (recipeRepository.isUsedInActivePlanOrOpenDraft(householdId, recipeId)) {
            throw new RecipeInUseException(
                    "Das Rezept steht in einem aktiven Plan oder in einem offenen Entwurf "
                            + "— es kann noch nicht gelöscht werden.");
        }
        recipeRepository.delete(householdId, recipeId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<NoteView> listNotes(String userId, long householdId, long recipeId) {
        membershipUseCase.requireMembership(householdId, userId);
        return requireRecipe(householdId, recipeId).notes().stream().map(this::toNoteView).toList();
    }

    @Override
    @Transactional
    public NoteView addNote(String userId, long householdId, long recipeId, String text) {
        membershipUseCase.requireMembership(householdId, userId);
        requireRecipe(householdId, recipeId);
        if (text == null || text.isBlank()) {
            throw new InvalidRecipeException("Eine Notiz ist erforderlich.");
        }
        RecipeNote saved = recipeRepository.addNote(householdId, recipeId, text.trim(), Instant.now(clock));
        return toNoteView(saved);
    }

    // --- Fachregeln der Orchestrierung -------------------------------------------------

    /**
     * Das erzeugte Rezept — ohne Quell-URL (Issue #45).
     *
     * <p>Fehlt dem Modell eine verwertbare Angabe, ist das ein Ausfall und
     * kein leeres Rezept: das Rezept entsteht dann nicht.
     */
    private Recipe generatedRecipe(long householdId, RecipeProposal proposal) {
        if (proposal == null || proposal.title() == null || proposal.title().isBlank()) {
            throw new ModelUnavailableException(
                    "Das Modell hat keine verwertbaren Angaben geliefert.");
        }
        List<RecipeIngredient> ingredients = new ArrayList<>();
        if (proposal.ingredients() != null) {
            int position = 0;
            for (PlanningModel.ProposedIngredient proposed : proposal.ingredients()) {
                if (proposed == null || proposed.name() == null || proposed.name().isBlank()) {
                    throw new ModelUnavailableException(
                            "Das Modell hat keine verwertbaren Angaben geliefert.");
                }
                ingredients.add(new RecipeIngredient(null, null, proposed.name().trim(),
                        proposed.amount(), blankToNull(proposed.unit()), blankToNull(proposed.note()),
                        proposed.price(), proposed.category(), position));
                position++;
            }
        }
        if (ingredients.isEmpty()) {
            throw new ModelUnavailableException(
                    "Das Modell hat keine verwertbaren Angaben geliefert.");
        }
        // Ohne Angabe des Modells gilt die Portionszahl des Haushalts.
        int baseServings = proposal.baseServings() == null || proposal.baseServings() < 1
                ? DEFAULT_BASE_SERVINGS : proposal.baseServings();
        Recipe recipe = new Recipe(null, householdId, null, proposal.title().trim(), baseServings,
                proposal.activeMinutes() == null ? 0 : proposal.activeMinutes(),
                proposal.totalMinutes() == null ? 0 : proposal.totalMinutes(),
                blankToNull(proposal.sourceHint()), ingredients, List.of(), Instant.now(clock));
        recipe.validate();
        return recipe;
    }

    private Recipe requireRecipe(long householdId, long recipeId) {
        return recipeRepository.findById(householdId, recipeId)
                .orElseThrow(() -> new RecipeNotFoundException("Das Rezept existiert nicht."));
    }

    /**
     * Die Quelle muss eine Webseite sein: ein leeres Feld oder ein fremdes
     * Schema ist ein Eingabefehler (400), kein technischer Ausfall.
     */
    private String validatedSourceUrl(String sourceUrl) {
        String url = sourceUrl == null ? "" : sourceUrl.trim();
        if (url.isEmpty()) {
            throw new InvalidRecipeException("Eine Quell-URL ist erforderlich.");
        }
        String scheme = url.contains("://") ? url.substring(0, url.indexOf("://")).toLowerCase(Locale.ROOT) : "";
        if (!ALLOWED_SCHEMES.contains(scheme)) {
            throw new InvalidRecipeException("Die Quell-URL muss mit http:// oder https:// beginnen.");
        }
        return url;
    }

    private String trimmedTitle(String title) {
        return title == null ? "" : title.trim();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private boolean matches(Recipe recipe, String needle, RecipeCategory category) {
        if (!needle.isEmpty()) {
            boolean inTitle = recipe.title() != null
                    && recipe.title().toLowerCase(Locale.ROOT).contains(needle);
            boolean inIngredient = recipe.ingredients().stream()
                    .anyMatch(ingredient -> ingredient.name() != null
                            && ingredient.name().toLowerCase(Locale.ROOT).contains(needle));
            if (!inTitle && !inIngredient) {
                return false;
            }
        }
        if (category != null) {
            boolean inCategory = recipe.ingredients().stream()
                    .anyMatch(ingredient -> ingredient.category() == category);
            if (!inCategory) {
                return false;
            }
        }
        return true;
    }

    private RecipeIngredient toIngredient(IngredientCommand command, int position) {
        if (command == null || command.name() == null || command.name().isBlank()) {
            throw new InvalidRecipeException("Eine Zutat braucht einen Namen.");
        }
        return new RecipeIngredient(null, null, command.name().trim(), command.amount(),
                blankToNull(command.unit()), blankToNull(command.note()), command.price(),
                command.category(), position);
    }

    // --- Übersetzung -------------------------------------------------------------------

    private ImportProposalView toProposal(String url, RecipeProposal proposal) {
        if (proposal == null || proposal.title() == null || proposal.title().isBlank()) {
            throw new ModelUnavailableException(
                    "Das Modell hat keine verwertbaren Angaben geliefert.");
        }
        List<IngredientProposalView> ingredients = new ArrayList<>();
        if (proposal.ingredients() != null) {
            for (PlanningModel.ProposedIngredient proposed : proposal.ingredients()) {
                ingredients.add(new IngredientProposalView(proposed.name(), proposed.amount(),
                        proposed.unit(), proposed.note(), proposed.price(), proposed.category()));
            }
        }
        List<String> hints = proposal.hints() == null ? List.of() : proposal.hints().stream()
                .filter(hint -> hint != null && !hint.isBlank())
                .toList();
        return new ImportProposalView(url, proposal.title(), proposal.baseServings(),
                proposal.activeMinutes(), proposal.totalMinutes(), proposal.sourceHint(),
                ingredients, hints);
    }

    private RecipeSummaryView toSummary(Recipe recipe) {
        List<RecipeCategory> categories = recipe.ingredients().stream()
                .map(RecipeIngredient::category)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        BigDecimal totalPrice = recipe.ingredients().stream()
                .map(RecipeIngredient::price)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new RecipeSummaryView(recipe.id(), recipe.title(), recipe.sourceUrl(),
                recipe.baseServings(), recipe.activeMinutes(), recipe.totalMinutes(),
                categories, totalPrice);
    }

    private RecipeView toView(Recipe recipe) {
        List<IngredientView> ingredients = recipe.ingredients().stream()
                .map(ingredient -> new IngredientView(ingredient.id(), ingredient.name(),
                        ingredient.amount(), ingredient.unit(), ingredient.note(), ingredient.price(),
                        ingredient.category(), ingredient.position()))
                .toList();
        List<NoteView> notes = recipe.notes().stream().map(this::toNoteView).toList();
        return new RecipeView(recipe.id(), recipe.sourceUrl(), recipe.title(), recipe.baseServings(),
                recipe.activeMinutes(), recipe.totalMinutes(), recipe.sourceHint(), ingredients, notes,
                recipe.createdAt());
    }

    private NoteView toNoteView(RecipeNote note) {
        return new NoteView(note.id(), note.text(), note.createdAt());
    }
}
