package de.householdmanager.adapters.outbound.persistence;

import de.householdmanager.application.port.out.HouseholdRuleRepository;
import de.householdmanager.domain.model.HouseholdRule;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/**
 * Ausgehender Adapter: setzt den ausgehenden Port
 * {@link HouseholdRuleRepository} auf JPA um — Hausregeln und ihre
 * Ausschlusslisten.
 *
 * <p>Hier — und nur hier — wird zwischen Persistenzmodell und Fachmodell
 * übersetzt. Die Ausschlüsse hängen über {@code rule_id} an ihrer Regel.
 */
@Repository
@RequiredArgsConstructor
public class HouseholdRuleRepositoryAdapter implements HouseholdRuleRepository {

    private final HouseholdRuleJpaRepository householdRuleJpaRepository;
    private final HouseholdRuleExclusionJpaRepository householdRuleExclusionJpaRepository;

    @Override
    public List<HouseholdRule> findByHousehold(long householdId) {
        return householdRuleJpaRepository.findAllByHouseholdIdOrderByIdAsc(householdId).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public void replace(long householdId, List<HouseholdRule> rules) {
        // Die bisherigen Regeln samt Ausschlüssen entfernen: die Ausschlüsse
        // hängen per ON DELETE CASCADE an ihrer Regel.
        householdRuleJpaRepository.deleteAllByHouseholdId(householdId);
        for (HouseholdRule rule : rules) {
            HouseholdRuleJpaEntity entity = householdRuleJpaRepository.save(HouseholdRuleJpaEntity.builder()
                    .householdId(householdId)
                    .ruleType(rule.ruleType())
                    .numericValue(rule.numericValue())
                    .textValue(rule.textValue())
                    .createdAt(Instant.now())
                    .build());
            for (String ingredient : rule.exclusions()) {
                householdRuleExclusionJpaRepository.save(HouseholdRuleExclusionJpaEntity.builder()
                        .ruleId(entity.getId())
                        .householdId(householdId)
                        .ingredientName(ingredient)
                        .createdAt(entity.getCreatedAt())
                        .build());
            }
        }
    }

    private HouseholdRule toDomain(HouseholdRuleJpaEntity entity) {
        List<String> exclusions = householdRuleExclusionJpaRepository
                .findAllByRuleIdOrderByIdAsc(entity.getId()).stream()
                .map(HouseholdRuleExclusionJpaEntity::getIngredientName)
                .toList();
        return new HouseholdRule(entity.getId(), entity.getHouseholdId(), entity.getRuleType(),
                entity.getNumericValue(), entity.getTextValue(), exclusions);
    }
}
