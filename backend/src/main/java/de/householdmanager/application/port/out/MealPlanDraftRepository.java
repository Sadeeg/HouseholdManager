package de.householdmanager.application.port.out;

import de.householdmanager.domain.model.MealPlanDraft;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Ausgehender Port: die Planentwürfe eines Haushalts.
 *
 * <p>Die Entwürfe tragen ihr Prüfergebnis mit: die Verstöße gehören zum
 * Entwurf und werden nicht neu berechnet (AC13). Verworfene Entwürfe
 * verschwinden aus der offenen Liste, bleiben aber stehen (AC30, AC50).
 *
 * <p>Implementierung:
 * {@code adapters.outbound.persistence.MealPlanDraftRepositoryAdapter}.
 */
public interface MealPlanDraftRepository {

    /** Die offenen Entwürfe des Haushalts. */
    List<MealPlanDraft> findOpen(long householdId);

    /** Alle Entwürfe des Haushalts (auch freigegebene und verworfene). */
    List<MealPlanDraft> findByHousehold(long householdId);

    /** Ein Entwurf des Haushalts. */
    Optional<MealPlanDraft> findById(long householdId, long draftId);

    /**
     * Speichert den Entwurf mit seinen Abenden und Verstößen: ein neuer Entwurf
     * wird angelegt, ein bestehender mit Abenden und Verstößen ersetzt.
     */
    MealPlanDraft save(MealPlanDraft draft);

    /** Löscht einen Entwurf mit seinen Abenden und Verstößen. */
    void delete(long householdId, long draftId);

    /** Gibt es einen offenen Entwurf, der mit dieser Periode beginnt? */
    boolean existsOpenWithPeriodStart(long householdId, LocalDate periodStart);
}
