package de.householdmanager.domain.model;

import java.time.LocalDate;

/**
 * Ein Abend in einem Planentwurf.
 *
 * <p>Je Abend genau ein Gericht. Fehlt das Rezept noch, trägt der Eintrag den
 * vom Modell vorgeschlagenen Titel und die vorgeschlagene Quelle — das Gericht
 * ist dann als fehlend gekennzeichnet (AC20) und kann aus dem Entwurf heraus
 * übernommen werden (AC21).
 */
public record MealPlanDraftEntry(
        Long id,
        long householdId,
        long draftId,
        LocalDate planDate,
        Long recipeId,
        String proposedTitle,
        String proposedSourceUrl,
        int servings,
        int position) {

    /** Fehlt das Rezept zu diesem Abend? */
    public boolean recipeMissing() {
        return recipeId == null;
    }
}
