package de.householdmanager.adapters.inbound.rest;

import de.householdmanager.adapters.inbound.rest.dto.ShoppingListItemRequest;
import de.householdmanager.adapters.inbound.rest.dto.ShoppingListItemResponse;
import de.householdmanager.adapters.inbound.rest.dto.ShoppingListResponse;
import de.householdmanager.application.port.in.CurrentUserPort;
import de.householdmanager.application.port.in.ShoppingListUseCase;
import de.householdmanager.domain.model.UserAccount;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Eingehender Adapter: HTTP → eingehender Port {@link ShoppingListUseCase}.
 *
 * <p>Die Liste ist eine Ableitung — der Adapter holt sie und gibt sie weiter.
 * Ein eigener Artikel ohne Bezeichnung wird 400 (AC46); das Löschen eines
 * eigenen Artikels lässt den Vorratsbestand unverändert (AC53).
 */
@RestController
@RequestMapping("api/households/{householdId}/shopping-list")
@RequiredArgsConstructor
public class ShoppingListController {

    private final ShoppingListUseCase shoppingListUseCase;
    private final CurrentUserPort currentUserPort;

    /** Die Einkaufsliste des Haushalts (AC37). */
    @GetMapping
    public ShoppingListResponse getShoppingList(@PathVariable long householdId) {
        return ShoppingListResponse.from(shoppingListUseCase.getShoppingList(currentUserId(), householdId));
    }

    /** Fügt einen eigenen Artikel hinzu (AC41). */
    @PostMapping("items")
    @ResponseStatus(HttpStatus.CREATED)
    public ShoppingListItemResponse addItem(@PathVariable long householdId,
            @Valid @RequestBody ShoppingListItemRequest request) {
        return ShoppingListItemResponse.from(
                shoppingListUseCase.addOwnItem(currentUserId(), householdId, request.toCommand()));
    }

    /** Löscht einen eigenen Artikel (AC53). */
    @DeleteMapping("items/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteItem(@PathVariable long householdId, @PathVariable long itemId) {
        shoppingListUseCase.deleteOwnItem(currentUserId(), householdId, itemId);
    }

    /** Haktt einen eigenen Artikel ab (AC43, AC44). */
    @PostMapping("items/{itemId}/check")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void checkItem(@PathVariable long householdId, @PathVariable long itemId) {
        shoppingListUseCase.checkOwnItem(currentUserId(), householdId, itemId);
    }

    /** Haktt einen abgeleiteten Artikel ab (AC43, AC44). */
    @PostMapping("entries/{planEntryId}/ingredients/{ingredientId}/check")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void checkIngredient(@PathVariable long householdId, @PathVariable long planEntryId,
            @PathVariable long ingredientId) {
        shoppingListUseCase.checkEntryIngredient(currentUserId(), householdId, planEntryId, ingredientId);
    }

    private String currentUserId() {
        return currentUserPort.currentUser().map(UserAccount::id)
                .orElseThrow(AuthController.NotAuthenticatedException::new);
    }
}
