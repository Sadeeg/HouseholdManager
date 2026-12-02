package de.householdmanager.application.port.in;

import de.householdmanager.domain.model.RecipeCategory;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Eingehender Port: Rezeptbestand eines Haushalts (Issue #38).
 *
 * <p>Alle Operationen setzen eine angemeldete Person voraus und prüfen ihre
 * Mitgliedschaft (über {@link MembershipUseCase}). Ohne Mitgliedschaft:
 * {@code MembershipRequiredException}.
 *
 * <p>Der Import ist zweistufig: erst {@link #proposeImport} (Vorschlag des
 * Modells, nichts gespeichert), dann {@link #saveRecipe} (die bestätigten
 * Angaben). Ein Rezept entsteht erst nach der Bestätigung (AC3).
 *
 * <p>Implementierung: {@code application.usecase.RecipeUseCaseImpl}.
 */
public interface RecipeUseCase {

    /** Eine Zutat, wie das Modell sie vorschlägt — noch unbestätigt. */
    record IngredientProposalView(String name, BigDecimal amount, String unit, String note,
                                  BigDecimal price, RecipeCategory category) {
    }

    /**
     * Der Vorschlag des Modells zur Bestätigung (AC2): Zutaten, Mengen,
     * Zeiten, Abteilungen, Preise und Hinweise.
     */
    record ImportProposalView(String sourceUrl, String title, Integer baseServings, Integer activeMinutes,
                              Integer totalMinutes, String sourceHint,
                              List<IngredientProposalView> ingredients, List<String> hints) {
    }

    /** Eine gespeicherte Zutat. */
    record IngredientView(Long id, String name, BigDecimal amount, String unit, String note,
                          BigDecimal price, RecipeCategory category, int position) {
    }

    /** Eine eigene Notiz zum Gericht. */
    record NoteView(Long id, String text, Instant createdAt) {
    }

    /** Ein gespeichertes Rezept mit seinen Zutaten und Notizen. */
    record RecipeView(Long id, String sourceUrl, String title, int baseServings, int activeMinutes,
                      int totalMinutes, String sourceHint, List<IngredientView> ingredients,
                      List<NoteView> notes, Instant createdAt) {
    }

    /** Ein Rezept in der Listenansicht (ohne Zutaten). */
    record RecipeSummaryView(Long id, String title, String sourceUrl, int baseServings, int activeMinutes,
                              int totalMinutes, List<RecipeCategory> categories, BigDecimal totalPrice) {
    }

    /** Die bestätigten Angaben einer Zutat. */
    record IngredientCommand(String name, BigDecimal amount, String unit, String note,
                             BigDecimal price, RecipeCategory category) {
    }

    /** Die bestätigten Angaben eines Rezepts — Grundlage des Speicherns (AC3). */
    record RecipeCommand(String sourceUrl, String title, int baseServings, int activeMinutes, int totalMinutes,
                         String sourceHint, List<IngredientCommand> ingredients, List<String> notes) {
    }

    /** Die Rezepte des Haushalts; optional gefiltert nach Suchbegriff und Abteilung (AC6). */
    List<RecipeSummaryView> listRecipes(String userId, long householdId, String query, RecipeCategory category);

    /** Ein Rezept mit Zutaten und Notizen (AC6). */
    RecipeView getRecipe(String userId, long householdId, long recipeId);

    /**
     * Holt die Quelle, lässt das Modell die Angaben vorschlagen und gibt den
     * Vorschlag zurück. Es wird nichts gespeichert (AC2, AC3, AC7).
     *
     * <p>Schlägt der Abruf oder der Modellaufruf fehl, wird kein Rezept
     * gespeichert und der Fehler wird als Fachfehler gemeldet.
     */
    ImportProposalView proposeImport(String userId, long householdId, String sourceUrl);

    /** Speichert die bestätigten Angaben als Rezept (AC3, AC4, AC8). */
    RecipeView saveRecipe(String userId, long householdId, RecipeCommand command);

    /**
     * Erzeugt das Rezept aus dem Gerichtstitel und speichert es — ohne
     * Quell-URL (Issue #45).
     *
     * <p>Das ist der Weg, wenn keine erreichbare Quelle vorliegt: das Modell
     * erfindet Zutaten, Mengen, Preise, Abteilungen und Zeiten zum
     * Gerichtstitel. Es entsteht genau ein Modellaufruf; das gespeicherte
     * Rezept trägt keine Quelle.
     *
     * @param dishTitle der Titel des Gerichts, für das das Rezept entsteht
     */
    RecipeView importGeneratedRecipe(String userId, long householdId, String dishTitle);

    /** Löscht ein Rezept samt seinen Notizen (AC51 — die Sperre folgt mit dem Plan). */
    void deleteRecipe(String userId, long householdId, long recipeId);

    /** Die Notizen eines Gerichts. */
    List<NoteView> listNotes(String userId, long householdId, long recipeId);

    /** Schreibt eine eigene Notiz zum Gericht. */
    NoteView addNote(String userId, long householdId, long recipeId, String text);
}
