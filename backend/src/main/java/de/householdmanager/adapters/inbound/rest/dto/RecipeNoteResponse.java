package de.householdmanager.adapters.inbound.rest.dto;

import de.householdmanager.application.port.in.RecipeUseCase.NoteView;
import java.time.Instant;

/**
 * Ausgehendes DTO: eine eigene Notiz zu einem Gericht.
 */
public record RecipeNoteResponse(Long id, String text, Instant createdAt) {

    public static RecipeNoteResponse from(NoteView view) {
        return new RecipeNoteResponse(view.id(), view.text(), view.createdAt());
    }
}
