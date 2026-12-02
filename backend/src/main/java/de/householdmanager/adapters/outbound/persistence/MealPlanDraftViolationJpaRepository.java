package de.householdmanager.adapters.outbound.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring-Data-Zugriff auf die Regelverstöße eines Entwurfs.
 */
interface MealPlanDraftViolationJpaRepository extends JpaRepository<MealPlanDraftViolationJpaEntity, Long> {

    List<MealPlanDraftViolationJpaEntity> findAllByDraftIdOrderByIdAsc(Long draftId);
}
