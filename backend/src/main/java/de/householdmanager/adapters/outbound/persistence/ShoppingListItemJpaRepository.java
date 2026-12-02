package de.householdmanager.adapters.outbound.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring-Data-Zugriff auf die eigenen Einkaufsartikel.
 */
interface ShoppingListItemJpaRepository extends JpaRepository<ShoppingListItemJpaEntity, Long> {

    List<ShoppingListItemJpaEntity> findAllByHouseholdIdOrderByIdAsc(Long householdId);

    Optional<ShoppingListItemJpaEntity> findByIdAndHouseholdId(Long id, Long householdId);
}
