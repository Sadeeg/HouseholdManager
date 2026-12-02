package de.householdmanager.application.port.out;

import de.householdmanager.domain.model.ShoppingListItem;
import de.householdmanager.domain.model.ShoppingListState;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Ausgehender Port: die Einkaufsliste eines Haushalts.
 *
 * <p>Die eigenen Artikel sind Zeilen; der Abhakzustand der abgeleiteten
 * Artikel steht in eigenen Zustandszeilen, die zur Planperiode gehören.
 *
 * <p>Implementierung:
 * {@code adapters.outbound.persistence.ShoppingListRepositoryAdapter}.
 */
public interface ShoppingListRepository {

    /** Die eigenen Artikel des Haushalts. */
    List<ShoppingListItem> findOwnItems(long householdId);

    /** Legt einen eigenen Artikel an. */
    ShoppingListItem addOwnItem(long householdId, ShoppingListItem item);

    /** Löscht einen eigenen Artikel — der Vorratsbestand bleibt unverändert. */
    void deleteOwnItem(long householdId, long itemId);

    /** Haktt einen eigenen Artikel ab oder nimmt den Haken zurück. */
    void markOwnItemChecked(long householdId, long itemId, boolean checked, Instant checkedAt);

    /** Die Abhakkennungen einer Planperiode. */
    List<ShoppingListState> findStates(long householdId, LocalDate periodStart);

    /** Speichert eine Abhakkennigung — je Planabend und Zutat genau eine. */
    ShoppingListState saveState(ShoppingListState state);
}
