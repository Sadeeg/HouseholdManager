package de.householdmanager.domain.model;

import java.time.LocalDate;

/**
 * Ein Abend im aktiven Plan.
 *
 * <p>Je Abend genau ein Gericht mit der Portionszahl des Haushalts. Ist der
 * Abend als ausgefallen markiert, trägt der Eintrag kein Rezept und keine
 * Portionen — der Plan umfasst trotzdem sieben Abende (AC35, AC36).
 */
public record MealPlanEntry(
        Long id,
        long householdId,
        long mealPlanId,
        LocalDate planDate,
        Long recipeId,
        int servings,
        int position) {
}
