package de.householdmanager.domain.model;

import java.math.BigDecimal;
import java.util.List;

/**
 * Eine Hausregel eines Haushalts.
 *
 * <p>Je Haushalt gibt es höchstens eine Regel je Regelart. Der Wert der
 * Regel steckt je nach Art im Zahlenwert ({@code numericValue}) oder im
 * Textwert ({@code textValue}); die Ausschlussliste gehört zur Regelart
 * {@link RuleType#EXCLUDE_INGREDIENT}.
 *
 * <p>Eine Regel ohne Wert wirkt nicht (AC12).
 */
public record HouseholdRule(
        Long id,
        Long householdId,
        RuleType ruleType,
        BigDecimal numericValue,
        String textValue,
        List<String> exclusions) {

    /** Die ausgeschlossenen Zutaten — leer, wenn die Regelart keine kennt. */
    public List<String> exclusions() {
        return exclusions == null ? List.of() : List.copyOf(exclusions);
    }

    /** Trägt diese Regel einen Wert, der auf die Prüfung wirkt? */
    public boolean hasValue() {
        if (ruleType == RuleType.EXCLUDE_INGREDIENT) {
            return !exclusions().isEmpty();
        }
        return numericValue != null || (textValue != null && !textValue.isBlank());
    }
}
