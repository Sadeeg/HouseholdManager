package de.householdmanager.domain.model;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Eine Bestandsbuchung: Zugang, Abgang oder Korrektur.
 *
 * <p>Beim Abgang ist die Menge negativ gebucht. Die Buchung gehört zum
 * Bestandsartikel und bleibt als Verlauf stehen.
 */
public record PantryMovement(
        Long id,
        long householdId,
        long stockId,
        BigDecimal amount,
        PantryMovementReason reason,
        Instant createdAt) {
}
