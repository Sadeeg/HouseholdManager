package de.householdmanager.adapters.inbound.rest.dto;

import de.householdmanager.application.port.in.RecipeUseCase.ImportProposalView;
import java.util.List;

/**
 * Ausgehendes DTO: der Vorschlag des Modells zur Bestätigung (AC2).
 *
 * <p>Der Vorschlag nennt Zutaten, Mengen, Zeiten, Abteilungen, Preise und
 * Hinweise. Quelltext und Modellantwort erscheinen hier <strong>nicht</strong>.
 */
public record RecipeImportProposalResponse(
        String sourceUrl,
        String title,
        Integer baseServings,
        Integer activeMinutes,
        Integer totalMinutes,
        String sourceHint,
        List<IngredientProposalResponse> ingredients,
        List<String> hints) {

    public static RecipeImportProposalResponse from(ImportProposalView view) {
        List<IngredientProposalResponse> ingredients = view.ingredients().stream()
                .map(IngredientProposalResponse::from)
                .toList();
        return new RecipeImportProposalResponse(view.sourceUrl(), view.title(), view.baseServings(),
                view.activeMinutes(), view.totalMinutes(), view.sourceHint(), ingredients, view.hints());
    }
}
