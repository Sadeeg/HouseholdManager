package de.householdmanager.application.port.in;

import java.math.BigDecimal;
import java.util.List;

/**
 * Eingehender Port: Hausregeln eines Haushalts (Issue #38).
 *
 * <p>Alle Operationen setzen eine angemeldete Person voraus und prüfen ihre
 * Mitgliedschaft (über {@link MembershipUseCase}).
 *
 * <p>Je Regelart {@code RuleType} gibt es höchstens einen Wert. Eine
 * Regelart ohne Wert wirkt nicht (AC12) und wird nicht gespeichert.
 *
 * <p>Implementierung: {@code application.usecase.HouseholdRuleUseCaseImpl}.
 */
public interface HouseholdRuleUseCase {

    /**
     * Eine Regel in der Anzeige. {@code numericValue}, {@code textValue} und
     * {@code exclusions} sind {@code null} bzw. leer, wenn die Regelart keinen
     * Wert trägt.
     */
    record RuleView(String ruleType, BigDecimal numericValue, String textValue, List<String> exclusions) {
    }

    /** Der gewünschte Wert einer Regelart; ohne Wert wirkt die Regel nicht. */
    record RuleCommand(String ruleType, BigDecimal numericValue, String textValue, List<String> exclusions) {
    }

    /** Die Regeln des Haushalts — je Regelart ein Eintrag, auch ohne Wert (AC9). */
    List<RuleView> listRules(String userId, long householdId);

    /**
     * Ersetzt die Regeln des Haushalts durch die gelieferten Werte (AC10).
     *
     * <p>Regelarten ohne Wert in der Eingabe werden entfernt — eine Regelart
     * ohne Wert wirkt nicht auf die Prüfung (AC12).
     */
    List<RuleView> updateRules(String userId, long householdId, List<RuleCommand> commands);
}
