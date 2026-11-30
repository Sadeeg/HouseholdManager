package de.householdmanager.domain.model;

import java.time.LocalDate;
import java.util.List;

/**
 * Der Plan eines Haushalts — je Abend ein Gericht.
 *
 * <p>Der Plan ist die freigegebene Form eines Entwurfs: der aktive Plan
 * endet an seinem letzten Abend ({@code periodEnd}), der Nachfolger beginnt am
 * Abend danach (AC33). Die Abende stehen in {@link MealPlanEntry}; ein
 * ausgefallener Abend bleibt als leerer Eintrag stehen, damit der Plan
 * weiterhin sieben Abende umfasst (AC36).
 */
public record MealPlan(
        Long id,
        long householdId,
        PlanStatus status,
        LocalDate periodStart,
        LocalDate periodEnd,
        List<MealPlanEntry> entries) {

    /** Die Abende des Plans in ihrer Reihenfolge. */
    public List<MealPlanEntry> entries() {
        return entries == null ? List.of() : List.copyOf(entries);
    }
}
