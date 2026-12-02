package de.householdmanager.adapters.inbound.rest.dto;

import de.householdmanager.application.port.in.RecipeUseCase.RecipeView;
import java.time.Instant;
import java.util.List;

/**
 * Ausgehendes DTO: ein gespeichertes Rezept mit Zutaten und Notizen.
 *
 * <p>Die Quell-URL ist optional: ein aus dem Gerichtstitel erzeugtes Rezept
 * hat keine (Issue #45).
 */
public record RecipeResponse(
        Long id,
        String sourceUrl,
        String title,
        int baseServings,
        int activeMinutes,
        int totalMinutes,
        String sourceHint,
        List<IngredientResponse> ingredients,
        List<RecipeNoteResponse> notes,
        Instant createdAt) {

    public static RecipeResponse from(RecipeView view) {
        List<IngredientResponse> ingredients = view.ingredients().stream()
                .map(IngredientResponse::from)
                .toList();
        List<RecipeNoteResponse> notes = view.notes().stream()
                .map(RecipeNoteResponse::from)
                .toList();
        return new RecipeResponse(view.id(), view.sourceUrl(), view.title(), view.baseServings(),
                view.activeMinutes(), view.totalMinutes(), view.sourceHint(), ingredients, notes,
                view.createdAt());
    }
}
