package de.householdmanager.adapters.outbound.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring-Data-Zugriff auf die Rezepte — Teil des ausgehenden Adapters.
 */
interface RecipeJpaRepository extends JpaRepository<RecipeJpaEntity, Long> {

    Optional<RecipeJpaEntity> findByIdAndHouseholdId(Long id, Long householdId);

    List<RecipeJpaEntity> findAllByHouseholdIdOrderByIdAsc(Long householdId);

    boolean existsByHouseholdIdAndSourceUrl(Long householdId, String sourceUrl);

    Optional<RecipeJpaEntity> findByHouseholdIdAndSourceUrl(Long householdId, String sourceUrl);

    /**
     * Steht das Rezept in einem aktiven Plan oder in einem offenen Entwurf?
     *
     * <p>Die Prüfung läuft als native Abfrage: die Plan- und Entwurfsdaten
     * gehören zum Fachkontext „Planung" (Phase 2) und haben in Phase 1 noch
     * keine Entity. Der Adapter entscheidet, wie er prüft — die Anwendung
     * kennt die Tabellen nicht.
     */
    @Query(value = """
            SELECT EXISTS (
                SELECT 1 FROM meal_plan_entry e
                JOIN meal_plan p ON p.id = e.meal_plan_id
                WHERE e.household_id = :householdId AND e.recipe_id = :recipeId
                  AND p.status = 'ACTIVE'
            ) OR EXISTS (
                SELECT 1 FROM meal_plan_draft_entry de
                JOIN meal_plan_draft d ON d.id = de.draft_id
                WHERE de.household_id = :householdId AND de.recipe_id = :recipeId
                  AND d.status = 'OPEN'
            )""", nativeQuery = true)
    boolean isUsedInActivePlanOrOpenDraft(@Param("householdId") Long householdId,
                                          @Param("recipeId") Long recipeId);
}
