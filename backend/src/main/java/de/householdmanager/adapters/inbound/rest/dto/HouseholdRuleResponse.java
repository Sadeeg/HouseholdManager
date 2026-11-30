package de.householdmanager.adapters.inbound.rest.dto;

import de.householdmanager.application.port.in.HouseholdRuleUseCase.RuleView;
import java.math.BigDecimal;
import java.util.List;

/**
 * Ausgehendes DTO: eine Hausregel in der Anzeige.
 *
 * <p>Die Oberfläche erhält je Regelart einen Eintrag — auch ohne Wert. Dann
 * bleibt das Feld sichtbar und die Oberfläche kann den fehlenden Wert
 * benennen.
 */
public record HouseholdRuleResponse(
        String ruleType,
        BigDecimal numericValue,
        String textValue,
        List<String> exclusions) {

    public static HouseholdRuleResponse from(RuleView view) {
        return new HouseholdRuleResponse(view.ruleType(), view.numericValue(),
                view.textValue(), view.exclusions());
    }
}
