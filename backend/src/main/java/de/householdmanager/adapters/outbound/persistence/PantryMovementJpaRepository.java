package de.householdmanager.adapters.outbound.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring-Data-Zugriff auf die Bestandsbuchungen.
 */
interface PantryMovementJpaRepository extends JpaRepository<PantryMovementJpaEntity, Long> {
}
