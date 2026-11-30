package de.householdmanager.domain.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Der Aufbau der Einkaufsliste aus einem Plan — Fachregel ohne Framework.
 *
 * <p>Die Zutaten der Gerichte werden mit dem Portionsfaktor skaliert: Menge
 * und Preis mit demselben Faktor, die Menge auf eine Nachkommastelle
 * gerundet (bei Stückzahl-Einheiten ganzzahlig). Zutaten ohne Zahl bleiben
 * unverändert.
 */
public final class ShoppingListBuilder {

    private ShoppingListBuilder() {
    }

    /**
     * Die Zeilen zu den Gerichten eines Plans.
     *
     * @param meals die Abende mit Gericht und Portionszahl
     * @param recipesById die Rezepte des Haushalts je Kennung
     */
    public static List<ShoppingListLine> lines(List<PlanMeal> meals, Map<Long, Recipe> recipesById) {
        List<ShoppingListLine> lines = new ArrayList<>();
        for (PlanMeal meal : meals) {
            if (meal == null || meal.recipeId() == null) {
                continue;
            }
            Recipe recipe = recipesById.get(meal.recipeId());
            if (recipe == null) {
                continue;
            }
            BigDecimal factor = PortionScaler.factor(meal.servings(), recipe.baseServings());
            for (RecipeIngredient ingredient : recipe.ingredients()) {
                lines.add(new ShoppingListLine(ingredient.name(),
                        PortionScaler.amount(ingredient.amount(), factor, ingredient.unit()),
                        ingredient.unit(),
                        PortionScaler.price(ingredient.price(), factor),
                        ingredient.category(),
                        null,
                        meal.entryId(),
                        ingredient.id(),
                        false,
                        null));
            }
        }
        return lines;
    }

    /** Die Summe der Preise der Vorkommen — der Planwert. */
    public static BigDecimal sumOfPrices(List<ShoppingListLine> lines) {
        BigDecimal sum = BigDecimal.ZERO;
        for (ShoppingListLine line : lines) {
            if (line.price() != null) {
                sum = sum.add(line.price());
            }
        }
        return sum.setScale(2, java.math.RoundingMode.HALF_UP);
    }
}
