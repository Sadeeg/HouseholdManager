package de.householdmanager.application.port.out;

import de.householdmanager.domain.model.HouseholdRule;
import de.householdmanager.domain.model.RecipeCategory;
import java.math.BigDecimal;
import java.util.List;

/**
 * Ausgehender Port: das Planungsmodell (Issue #38).
 *
 * <p>Die Anwendung fragt das Modell, sie kennt den Anbieter nicht: der
 * Adapter spricht einen OpenAI-kompatiblen Endpunkt an. Das Modell liefert
 * <em>Vorschläge</em> — die Anwendung entscheidet, was daraus wird, und
 * prüft die Hausregeln selbst (die Anwendung setzt die Invariante).
 *
 * <p>Ohne hinterlegten Schlüssel meldet der Adapter
 * {@code ModelUnavailableException} (503). Quelltext und Modellantwort
 * erscheinen nie in der Antwort.
 *
 * <p>Implementierung: {@code adapters.outbound.model.OpenAiPlanningModelAdapter}.
 */
public interface PlanningModel {

    /** Der Auftrag: die Quelle und ihr Text. */
    record RecipeExtractionRequest(String sourceUrl, String sourceText) {
    }

    /** Eine vom Modell vorgeschlagene Zutat. */
    record ProposedIngredient(String name, BigDecimal amount, String unit, String note,
                              BigDecimal price, RecipeCategory category) {
    }

    /**
     * Der Vorschlag zu einem Rezept (AC2): Titel, Basisportionen, Zeiten,
     * Abteilungen, Preise und Hinweise.
     */
    record RecipeProposal(String title, Integer baseServings, Integer activeMinutes, Integer totalMinutes,
                          String sourceHint, List<ProposedIngredient> ingredients, List<String> hints) {
    }

    /** Ein Rezept aus dem Bestand, das das Modell als Kandidat nutzen darf. */
    record CandidateRecipe(Long id, String title, List<String> ingredients) {
    }

    /** Ein vom Modell vorgeschlagener Abend. */
    record ProposedMeal(String title, Long recipeId, String sourceUrl, Integer servings) {
    }

    /** Der Vorschlag für einen Plan: je Abend ein Gericht. */
    record PlanProposal(List<ProposedMeal> meals) {
    }

    /**
     * Der Auftrag für die Planerzeugung (Phase 2): die Hausregeln, die
     * Kandidaten aus dem Bestand, der Gerichtsverlauf der letzten Wochen und
     * — beim Nachbessern — die bereits erkannten Verstöße.
     *
     * @param previousViolations die Verstöße des letzten Vorschlags, leer beim ersten Versuch
     */
    record PlanRequest(String householdName, List<HouseholdRule> rules, List<CandidateRecipe> candidates,
                       List<String> recentMeals, List<String> previousViolations) {
    }

    /**
     * Lässt das Modell die Angaben zu einer Quelle vorschlagen (AC2).
     *
     * <p>Der Aufruf passiert außerhalb der schreibenden Transaktion: ein
     * langer Modellaufruf darf keine Datenbanktransaktion offen halten.
     */
    RecipeProposal proposeRecipe(RecipeExtractionRequest request);

    /**
     * Lässt das Modell ein Rezept zum genannten Gericht <em>erfinden</em> —
     * ohne Quelle (Issue #45).
     *
     * <p>Das ist der Weg, wenn keine erreichbare Quelle vorliegt: das Modell
     * nennt Zutaten, Mengen, Preise, Abteilungen und Zeiten zum Gerichtstitel.
     * Das Ergebnis trägt keine Quell-URL — die Anwendung entscheidet, dass
     * das Rezept ohne Quelle gespeichert wird.
     *
     * @param dishTitle der Titel des Gerichts, für das ein Rezept entstehen soll
     */
    RecipeProposal composeRecipe(String dishTitle);

    /**
     * Lässt das Modell einen Plan vorschlagen (Phase 2).
     *
     * <p>Die Anwendung prüft den Vorschlag gegen die Hausregeln und ruft das
     * Modell bei Verstößen erneut — mit den Verstößen im Auftrag.
     */
    PlanProposal proposePlan(PlanRequest request);
}
