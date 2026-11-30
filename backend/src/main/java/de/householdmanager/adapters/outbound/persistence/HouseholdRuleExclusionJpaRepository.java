package de.householdmanager.adapters.outbound.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring-Data-Zugriff auf die ausgeschlossenen Zutaten — Teil des
 * ausgehenden Adapters.
 */
interface HouseholdRuleExclusionJpaRepository extends JpaRepository<HouseholdRuleExclusionJpaEntity, Long> {

    List<HouseholdRuleExclusionJpaEntity> findAllByRuleIdOrderByIdAsc(Long ruleId);
}
