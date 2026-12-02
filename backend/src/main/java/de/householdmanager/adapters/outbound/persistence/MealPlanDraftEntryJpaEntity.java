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
 * Persistenzmodell eines Abends im Planentwurf.
 *
 * <p>Solange das Rezept fehlt, trägt der Eintrag den vom Modell vorgeschlagenen
 * Titel und die vorgeschlagene Quelle.
 */
@Entity
@Table(name = "meal_plan_draft_entry")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MealPlanDraftEntryJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "household_id", nullable = false)
    private Long householdId;

    @Column(name = "draft_id", nullable = false)
    private Long draftId;

    @Column(name = "plan_date", nullable = false)
    private LocalDate planDate;

    @Column(name = "recipe_id")
    private Long recipeId;

    @Column(name = "proposed_title", length = 300)
    private String proposedTitle;

    @Column(name = "proposed_source_url", length = 1000)
    private String proposedSourceUrl;

    @Column(name = "servings", nullable = false)
    private int servings;

    @Column(name = "position", nullable = false)
    private int position;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
