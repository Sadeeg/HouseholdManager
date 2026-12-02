package de.householdmanager.adapters.outbound.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Persistenzmodell eines Abends im Plan.
 *
 * <p>Gehört über {@code meal_plan_id} zum Plan und über {@code recipe_id} zum
 * Rezept — ohne {@code @ManyToOne}. Ein ausgefallener Abend trägt kein Rezept
 * und keine Portionen.
 */
@Entity
@Table(name = "meal_plan_entry")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MealPlanEntryJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "household_id", nullable = false)
    private Long householdId;

    @Column(name = "meal_plan_id", nullable = false)
    private Long mealPlanId;

    @Column(name = "plan_date", nullable = false)
    private LocalDate planDate;

    @Column(name = "recipe_id")
    private Long recipeId;

    @Column(name = "servings", nullable = false)
    private int servings;

    @Column(name = "position", nullable = false)
    private int position;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
