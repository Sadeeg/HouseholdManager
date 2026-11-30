package de.householdmanager.adapters.inbound.rest;

import de.householdmanager.adapters.inbound.rest.dto.PlanningStatisticsResponse;
import de.householdmanager.application.port.in.CurrentUserPort;
import de.householdmanager.application.port.in.PlanningStatisticsUseCase;
import de.householdmanager.domain.model.UserAccount;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Eingehender Adapter: HTTP → eingehender Port
 * {@link PlanningStatisticsUseCase}.
 *
 * <p>Je abgeschlossene Planperiode: Budget-Auslastung, Einkaufsvolumen und
 * die Zahl der verworfenen Entwürfe (AC50).
 */
@RestController
@RequestMapping("api/households/{householdId}/planning-statistics")
@RequiredArgsConstructor
public class PlanningStatisticsController {

    private final PlanningStatisticsUseCase planningStatisticsUseCase;
    private final CurrentUserPort currentUserPort;

    @GetMapping
    public List<PlanningStatisticsResponse> statistics(@PathVariable long householdId) {
        return planningStatisticsUseCase.statistics(currentUserId(), householdId).stream()
                .map(PlanningStatisticsResponse::from)
                .toList();
    }

    private String currentUserId() {
        return currentUserPort.currentUser().map(UserAccount::id)
                .orElseThrow(AuthController.NotAuthenticatedException::new);
    }
}
