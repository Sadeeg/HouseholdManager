package de.householdmanager.application.port.in;

import de.householdmanager.domain.model.RecipeCategory;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Eingehender Port: die Einkaufsliste eines Haushalts (Issue #38, Phase 2).
 *
 * <p>Die Liste ist eine Ableitung: aktiver Plan + eigene Artikel −
 * Vorratsbestand. Die eigenen Artikel sind der einzige eigene Teil — sie
 * überstehen den Wechsel des aktiven Plans (AC42).
 *
 * <p>Implementierung: {@code application.usecase.ShoppingListUseCaseImpl}.
 */
public interface ShoppingListUseCase {

    /** Eine Zeile der Einkaufsliste. */
    record ShoppingListItemView(Long id, String name, BigDecimal amount, String unit, BigDecimal price,
                                 RecipeCategory category, boolean checked, boolean own,
                                 Long planEntryId, Long ingredientId) {
    }

    /** Die Summe einer Abteilung (AC39). */
    record CategorySumView(RecipeCategory category, BigDecimal sum) {
    }

    /** Die Einkaufsliste mit Abteilungssummen und Gesamtsumme. */
    record ShoppingListView(List<ShoppingListItemView> items, List<CategorySumView> categorySums,
                             BigDecimal total, LocalDate periodStart) {
    }

    /** Ein eigener Einkaufsartikel — ohne Bezeichnung wird er abgelehnt (AC46). */
    record ItemCommand(String name, BigDecimal amount, String unit, BigDecimal price, RecipeCategory category) {
    }

    /** Die Einkaufsliste des Haushalts (AC37–AC40, AC43). */
    ShoppingListView getShoppingList(String userId, long householdId);

    /** Fügt einen eigenen Artikel hinzu (AC41). */
    ShoppingListItemView addOwnItem(String userId, long householdId, ItemCommand command);

    /** Löscht einen eigenen Artikel; der Vorratsbestand bleibt unverändert (AC53). */
    void deleteOwnItem(String userId, long householdId, long itemId);

    /** Haktt einen eigenen Artikel ab — der Bestand steigt um die Menge (AC44). */
    void checkOwnItem(String userId, long householdId, long itemId);

    /** Haktt einen abgeleiteten Artikel ab — der Zustand gilt für alle (AC43, AC44). */
    void checkEntryIngredient(String userId, long householdId, long planEntryId, long ingredientId);
}
