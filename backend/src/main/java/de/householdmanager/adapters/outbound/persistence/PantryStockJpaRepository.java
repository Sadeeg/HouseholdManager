package de.householdmanager.adapters.outbound.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring-Data-Zugriff auf den Vorratsbestand.
 */
interface PantryStockJpaRepository extends JpaRepository<PantryStockJpaEntity, Long> {

    List<PantryStockJpaEntity> findAllByHouseholdIdOrderByNameAsc(Long householdId);

    Optional<PantryStockJpaEntity> findByIdAndHouseholdId(Long id, Long householdId);

    Optional<PantryStockJpaEntity> findByHouseholdIdAndNameAndUnit(Long householdId, String name, String unit);
}
