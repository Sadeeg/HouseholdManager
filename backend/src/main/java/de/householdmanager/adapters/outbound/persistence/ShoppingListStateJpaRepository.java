package de.householdmanager.adapters.outbound.persistence;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring-Data-Zugriff auf die Abhakkennungen einer Planperiode.
 */
interface ShoppingListStateJpaRepository extends JpaRepository<ShoppingListStateJpaEntity, Long> {

    List<ShoppingListStateJpaEntity> findAllByHouseholdIdAndPeriodStartOrderByIdAsc(Long householdId,
            LocalDate periodStart);
}
