package de.householdmanager.adapters.outbound.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Persistenzmodell des Abhakzustands eines abgeleiteten Einkaufsartikels.
 *
 * <p>Der Zustand gehört zur Planperiode ({@code period_start}) — er bleibt
 * sichtbar, bis der aktive Plan wechselt.
 */
@Entity
@Table(name = "shopping_list_state")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ShoppingListStateJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "household_id", nullable = false)
    private Long householdId;

    @Column(name = "period_start", nullable = false)
    private LocalDate periodStart;

    @Column(name = "plan_entry_id", nullable = false)
    private Long planEntryId;

    @Column(name = "ingredient_id", nullable = false)
    private Long ingredientId;

    @Column(name = "bought_amount", precision = 12, scale = 2)
    private BigDecimal boughtAmount;

    @Column(name = "bought_at", nullable = false)
    private Instant boughtAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
