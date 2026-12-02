package de.householdmanager.domain.model;

import java.time.Instant;

/**
 * Eine eigene Notiz zum Gericht.
 *
 * <p>Notizen gehören zum Rezept und werden mit diesem gelöscht (AC51).
 */
public record RecipeNote(
        Long id,
        Long recipeId,
        String text,
        Instant createdAt) {
}
