package de.householdmanager.domain.model;

/**
 * Die Abteilung einer Zutat — die feste Einteilung des Einkaufs.
 *
 * <p>Die Abteilung entscheidet, unter welcher Überschrift die Zutat auf der
 * Einkaufsliste steht (Obst &amp; Gemüse, Fleisch &amp; Wurst, …).
 */
public enum RecipeCategory {

    PRODUCE,
    MEAT,
    SEAFOOD,
    DAIRY_EGGS,
    GROCERIES,
    DRINKS,
    SPICES_PANTRY
}
