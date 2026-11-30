package de.householdmanager.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Ein Planentwurf — der noch nicht freigegebene Planvorschlag.
 *
 * <p>Der Entwurf umfasst sieben Abende (AC16) und trägt sein Prüfergebnis
 * mit: die {@link MealPlanDraftViolation}s bleiben am Entwurf stehen, damit
 * geänderte Hausregeln erst für neu erzeugte Entwürfe wirken (AC13).
 *
 * <p>{@code planValue} ist die Summe der skalierten Rezeptpreise, {@code
 * netValue} die Einkaufsliste nach Vorratsabzug (AC26).
 */
public record MealPlanDraft(
        Long id,
        long householdId,
        DraftStatus status,
        LocalDate periodStart,
        LocalDate periodEnd,
        BigDecimal planValue,
        BigDecimal netValue,
        List<MealPlanDraftEntry> entries,
        List<MealPlanDraftViolation> violations) {

    /** Die Abende des Entwurfs in ihrer Reihenfolge. */
    public List<MealPlanDraftEntry> entries() {
        return entries == null ? List.of() : List.copyOf(entries);
    }

    /** Die Regelverstöße des Entwurfs. */
    public List<MealPlanDraftViolation> violations() {
        return violations == null ? List.of() : List.copyOf(violations);
    }

    /** Sind noch Verstöße offen? Dann ist der Entwurf nicht freigebbar (AC25). */
    public boolean hasOpenViolations() {
        return !violations().isEmpty();
    }
}
