package de.householdmanager.domain.model;

/**
 * Ein Regelverstoß eines Planentwurfs.
 *
 * <p>Jede Verstoßart wird benannt: {@code ruleType} nennt die verletzte
 * Regel, {@code message} den Sachverhalt in einem Satz (AC24). Die Verstöße
 * gehören zum Entwurf und werden nicht bei jeder Anzeige neu berechnet
 * (AC13).
 */
public record MealPlanDraftViolation(
        Long id,
        long householdId,
        long draftId,
        RuleType ruleType,
        String message) {
}
