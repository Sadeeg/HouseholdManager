package de.householdmanager.adapters.outbound.persistence;

import de.householdmanager.domain.model.DraftStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring-Data-Zugriff auf die Planentwürfe.
 */
interface MealPlanDraftJpaRepository extends JpaRepository<MealPlanDraftJpaEntity, Long> {

    List<MealPlanDraftJpaEntity> findAllByHouseholdIdAndStatusOrderByIdAsc(Long householdId, DraftStatus status);

    List<MealPlanDraftJpaEntity> findAllByHouseholdIdOrderByIdAsc(Long householdId);

    Optional<MealPlanDraftJpaEntity> findByIdAndHouseholdId(Long id, Long householdId);

    boolean existsByHouseholdIdAndStatusAndPeriodStart(Long householdId, DraftStatus status, LocalDate periodStart);
}
