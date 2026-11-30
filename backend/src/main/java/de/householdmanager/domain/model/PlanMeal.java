package de.householdmanager.domain.model;

import java.math.BigDecimal;

/**
 * Ein Abend mit seinem Gericht — die Grundlage der Einkaufsliste.
 *
 * <p>Der Eintrag des Plans und der Eintrag des Entwurfs liefern dieselben
 * Angaben: welcher Abend, welches Rezept, welche Portionszahl.
 */
public record PlanMeal(Long entryId, Long recipeId, String title, int servings) {
}
