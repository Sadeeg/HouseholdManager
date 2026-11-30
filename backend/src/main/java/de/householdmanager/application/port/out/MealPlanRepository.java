package de.householdmanager.application.port.out;

import de.householdmanager.domain.model.MealPlan;
import java.util.Optional;

/**
 * Ausgehender Port: die Pläne eines Haushalts.
 *
 * <p>Genau ein Plan je Haushalt ist aktiv; er endet an seinem letzten Abend.
 * Wird ein Nachfolger freigegeben, endet der bisherige Plan und bleibt als
 * abgeschlossene Periode stehen.
 *
 * <p>Implementierung: {@code adapters.outbound.persistence.MealPlanRepositoryAdapter}.
 */
public interface MealPlanRepository {

    /** Der aktive Plan des Haushalts (mit seinen Abenden). */
    Optional<MealPlan> findActive(long householdId);

    /** Ein Plan des Haushalts. */
    Optional<MealPlan> findById(long householdId, long planId);

    /**
     * Speichert den Plan mit seinen Abenden: ein neuer Plan wird angelegt, ein
     * bestehender wird mit seinen Abenden ersetzt.
     */
    MealPlan save(MealPlan plan);

    /** Beendet den aktiven Plan — er endet an seinem letzten Abend. */
    void endActive(long householdId);
}
