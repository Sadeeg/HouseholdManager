package de.householdmanager.adapters.outbound.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring-Data-Zugriff auf die Abende eines Entwurfs.
 */
interface MealPlanDraftEntryJpaRepository extends JpaRepository<MealPlanDraftEntryJpaEntity, Long> {

    List<MealPlanDraftEntryJpaEntity> findAllByDraftIdOrderByPositionAsc(Long draftId);
}
