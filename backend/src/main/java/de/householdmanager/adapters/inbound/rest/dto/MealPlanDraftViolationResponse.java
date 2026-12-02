package de.householdmanager.adapters.inbound.rest.dto;

import de.householdmanager.application.port.in.MealPlanUseCase.DraftViolationView;
import de.householdmanager.domain.model.RuleType;

/**
 * Ausgehendes DTO: ein Regelverstoß eines Entwurfs — die Verstoßart wird
 * benannt (AC24).
 */
public record MealPlanDraftViolationResponse(
        Long id,
        RuleType ruleType,
        String message) {

    public static MealPlanDraftViolationResponse from(DraftViolationView view) {
        return new MealPlanDraftViolationResponse(view.id(), view.ruleType(), view.message());
    }
}
