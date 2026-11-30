package de.householdmanager.adapters.inbound.rest.dto;

import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * Eingehendes DTO: die gewünschten Werte der Hausregeln (AC10).
 *
 * <p>Je Regelart ein Eintrag. Eine Regelart ohne Wert (kein Zahlenwert, kein
 * Text, keine Ausschlüsse) wirkt nicht (AC12) und wird entfernt.
 */
public record HouseholdRuleRequest(
        @Size(max = 30, message = "Die Regelart ist zu lang.")
        String ruleType,
        BigDecimal numericValue,
        @Size(max = 200, message = "Der Textwert ist zu lang.")
        String textValue,
        @Size(max = 50, message = "Zu viele Ausschlüsse.")
        List<@Size(max = 200, message = "Der Zutatenname ist zu lang.") String> exclusions) {
}
