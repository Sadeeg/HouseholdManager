package de.householdmanager.application.port.out;

import de.householdmanager.domain.model.HouseholdRule;
import java.util.List;

/**
 * Ausgehender Port: die Hausregeln eines Haushalts.
 *
 * <p>Je Haushalt gibt es höchstens eine Regel je Regelart. Der Adapter
 * entscheidet, wie das gespeichert wird (JPA).
 *
 * <p>Implementierung:
 * {@code adapters.outbound.persistence.HouseholdRuleRepositoryAdapter}.
 */
public interface HouseholdRuleRepository {

    /** Die gesetzten Regeln des Haushalts (ohne Regelarten ohne Wert). */
    List<HouseholdRule> findByHousehold(long householdId);

    /**
     * Ersetzt die Regeln des Haushalts: die gelieferten Regeln gelten danach,
     * alle anderen sind entfernt.
     */
    void replace(long householdId, List<HouseholdRule> rules);
}
