package de.householdmanager.adapters.outbound.persistence;

import de.householdmanager.domain.model.PlanStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring-Data-Zugriff auf die Pläne — Teil des ausgehenden Adapters.
 */
interface MealPlanJpaRepository extends JpaRepository<MealPlanJpaEntity, Long> {

    Optional<MealPlanJpaEntity> findByHouseholdIdAndStatus(Long householdId, PlanStatus status);

    Optional<MealPlanJpaEntity> findByIdAndHouseholdId(Long id, Long householdId);

    List<MealPlanJpaEntity> findAllByHouseholdIdOrderByIdAsc(Long householdId);
}
