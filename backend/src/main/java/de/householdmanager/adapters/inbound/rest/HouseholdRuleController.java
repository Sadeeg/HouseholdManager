package de.householdmanager.adapters.inbound.rest;

import de.householdmanager.adapters.inbound.rest.dto.HouseholdRuleRequest;
import de.householdmanager.adapters.inbound.rest.dto.HouseholdRuleResponse;
import de.householdmanager.application.port.in.CurrentUserPort;
import de.householdmanager.application.port.in.HouseholdRuleUseCase;
import de.householdmanager.application.port.in.HouseholdRuleUseCase.RuleCommand;
import de.householdmanager.domain.model.UserAccount;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Eingehender Adapter: HTTP → eingehender Port {@link HouseholdRuleUseCase}.
 *
 * <p>Der Adapter übersetzt nur. Das Lesen liefert je Regelart einen Eintrag
 * (auch ohne Wert), das Schreiben ersetzt die Regeln des Haushalts.
 *
 * <p>Jede Anfrage verlangt eine angemeldete Person; ihre Mitgliedschaft
 * prüft der Use Case (403 ohne sie).
 */
@RestController
@RequestMapping("api/households/{householdId}/household-rules")
@RequiredArgsConstructor
public class HouseholdRuleController {

    private final HouseholdRuleUseCase householdRuleUseCase;
    private final CurrentUserPort currentUserPort;

    @GetMapping
    public List<HouseholdRuleResponse> listRules(@PathVariable long householdId) {
        return householdRuleUseCase.listRules(currentUserId(), householdId).stream()
                .map(HouseholdRuleResponse::from)
                .toList();
    }

    @PutMapping
    public List<HouseholdRuleResponse> updateRules(
            @PathVariable long householdId, @Valid @RequestBody List<HouseholdRuleRequest> requests) {
        List<RuleCommand> commands = requests.stream()
                .map(request -> new RuleCommand(request.ruleType(), request.numericValue(),
                        request.textValue(), request.exclusions()))
                .toList();
        return householdRuleUseCase.updateRules(currentUserId(), householdId, commands).stream()
                .map(HouseholdRuleResponse::from)
                .toList();
    }

    private String currentUserId() {
        return currentUserPort.currentUser().map(UserAccount::id)
                .orElseThrow(AuthController.NotAuthenticatedException::new);
    }
}
