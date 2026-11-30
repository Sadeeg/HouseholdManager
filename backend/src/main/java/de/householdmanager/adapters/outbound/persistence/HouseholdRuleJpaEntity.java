package de.householdmanager.adapters.outbound.persistence;

import de.householdmanager.domain.model.RuleType;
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
 * Persistenzmodell einer Hausregel.
 *
 * <p>Gehört über {@code household_id} am Haushalt — ohne
 * {@code @ManyToOne}, so wie im ganzen Projekt. Je Haushalt gibt es höchstens
 * eine Regel je Regelart.
 */
@Entity
@Table(name = "household_rule")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HouseholdRuleJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "household_id", nullable = false)
    private Long householdId;

    @Enumerated(EnumType.STRING)
    @Column(name = "rule_type", nullable = false, length = 30)
    private RuleType ruleType;

    @Column(name = "numeric_value", precision = 12, scale = 2)
    private BigDecimal numericValue;

    @Column(name = "text_value", length = 200)
    private String textValue;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
