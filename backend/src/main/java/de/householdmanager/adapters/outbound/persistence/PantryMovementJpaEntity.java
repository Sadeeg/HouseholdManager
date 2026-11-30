package de.householdmanager.adapters.outbound.persistence;

import de.householdmanager.domain.model.PantryMovementReason;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Persistenzmodell einer Bestandsbuchung.
 *
 * <p>Beim Abgang ist die Menge negativ gebucht; der Grund benennt die Art der
 * Buchung.
 */
@Entity
@Table(name = "pantry_movement")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PantryMovementJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "household_id", nullable = false)
    private Long householdId;

    @Column(name = "stock_id", nullable = false)
    private Long stockId;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, length = 20)
    private PantryMovementReason reason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
