package de.householdmanager.adapters.inbound.rest;

import de.householdmanager.adapters.inbound.rest.dto.PantryConsumptionRequest;
import de.householdmanager.adapters.inbound.rest.dto.PantryStockCorrectionRequest;
import de.householdmanager.adapters.inbound.rest.dto.PantryStockRequest;
import de.householdmanager.adapters.inbound.rest.dto.PantryStockResponse;
import de.householdmanager.application.port.in.CurrentUserPort;
import de.householdmanager.application.port.in.PantryUseCase;
import de.householdmanager.domain.model.UserAccount;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Eingehender Adapter: HTTP → eingehender Port {@link PantryUseCase}.
 *
 * <p>Eine Verbrauchsbuchung, die mehr abbucht als vorhanden ist, wird 400 und
 * benennt den Artikel (AC49).
 */
@RestController
@RequestMapping("api/households/{householdId}/pantry")
@RequiredArgsConstructor
public class PantryController {

    private final PantryUseCase pantryUseCase;
    private final CurrentUserPort currentUserPort;

    /** Der Vorratsbestand des Haushalts (AC47). */
    @GetMapping
    public List<PantryStockResponse> listStocks(@PathVariable long householdId) {
        return pantryUseCase.listStocks(currentUserId(), householdId).stream()
                .map(PantryStockResponse::from)
                .toList();
    }

    /** Nimmt einen Artikel in den Vorrat auf. */
    @PostMapping("stocks")
    @ResponseStatus(HttpStatus.CREATED)
    public PantryStockResponse addStock(@PathVariable long householdId,
            @Valid @RequestBody PantryStockRequest request) {
        return PantryStockResponse.from(
                pantryUseCase.addStock(currentUserId(), householdId, request.toCommand()));
    }

    /** Korrigiert den Bestand von Hand. */
    @PutMapping("stocks/{stockId}")
    public PantryStockResponse correctStock(@PathVariable long householdId, @PathVariable long stockId,
            @Valid @RequestBody PantryStockCorrectionRequest request) {
        return PantryStockResponse.from(
                pantryUseCase.correctStock(currentUserId(), householdId, stockId, request.amount()));
    }

    /** Bucht einen Verbrauch — der Bestand sinkt (AC48). */
    @PostMapping("stocks/{stockId}/consumptions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void consume(@PathVariable long householdId, @PathVariable long stockId,
            @Valid @RequestBody PantryConsumptionRequest request) {
        pantryUseCase.consume(currentUserId(), householdId, stockId, request.amount());
    }

    private String currentUserId() {
        return currentUserPort.currentUser().map(UserAccount::id)
                .orElseThrow(AuthController.NotAuthenticatedException::new);
    }
}
