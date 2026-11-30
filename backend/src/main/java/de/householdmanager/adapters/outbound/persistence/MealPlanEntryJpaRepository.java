package de.householdmanager.adapters.outbound.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring-Data-Zugriff auf die Abende eines Plans.
 */
interface MealPlanEntryJpaRepository extends JpaRepository<MealPlanEntryJpaEntity, Long> {

    List<MealPlanEntryJpaEntity> findAllByMealPlanIdOrderByPositionAsc(Long mealPlanId);
}
