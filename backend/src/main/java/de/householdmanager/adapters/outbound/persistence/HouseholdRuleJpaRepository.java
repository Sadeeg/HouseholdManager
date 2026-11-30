package de.householdmanager.adapters.outbound.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring-Data-Zugriff auf die Hausregeln — Teil des ausgehenden Adapters.
 */
interface HouseholdRuleJpaRepository extends JpaRepository<HouseholdRuleJpaEntity, Long> {

    List<HouseholdRuleJpaEntity> findAllByHouseholdIdOrderByIdAsc(Long householdId);

    /**
     * Entfernt die Regeln eines Haushalts.
     *
     * <p>Das Löschen ist eine <strong>abgesetzte</strong> Löschung, kein
     * abgeleitetes Löschen: Hibernate schiebt gelöschte Zeilen ans Ende des
     * Flush und würde sie erst nach dem neuen Speichern ausführen — das
     * verletzt die Eindeutigkeit von {@code (household_id, rule_type)}. Die
     * abgesetzte Löschung trifft die Datenbank sofort; die Ausschlüsse
     * entfernt die Datenbank per {@code ON DELETE CASCADE}.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from HouseholdRuleJpaEntity rule where rule.householdId = :householdId")
    void deleteAllByHouseholdId(@Param("householdId") Long householdId);
}
