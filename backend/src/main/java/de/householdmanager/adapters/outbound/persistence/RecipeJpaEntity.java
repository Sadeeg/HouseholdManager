package de.householdmanager.adapters.outbound.persistence;

import de.householdmanager.domain.model.Recipe;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Persistenzmodell des Rezepts.
 *
 * <p>Bleibt im ausgehenden Adapter: das Fachmodell
 * ({@code domain.model.Recipe}) kennt weder JPA noch Tabellen. Das Rezept
 * hängt über {@code household_id} am Haushalt — ohne {@code @ManyToOne}, so
 * wie im ganzen Projekt.
 */
@Entity
@Table(name = "recipe")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecipeJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "household_id", nullable = false)
    private Long householdId;

    /** Die Quelle ist optional: ein erzeugtes Rezept hat keine (Issue #45). */
    @Column(name = "source_url", nullable = true, length = 1000)
    private String sourceUrl;

    @Column(name = "title", nullable = false, length = 300)
    private String title;

    @Column(name = "base_servings", nullable = false)
    private int baseServings;

    @Column(name = "active_minutes", nullable = false)
    private int activeMinutes;

    @Column(name = "total_minutes", nullable = false)
    private int totalMinutes;

    @Column(name = "source_hint", length = 2000)
    private String sourceHint;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
