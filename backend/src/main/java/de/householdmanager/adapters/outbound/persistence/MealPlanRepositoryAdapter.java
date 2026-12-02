package de.householdmanager.adapters.outbound.persistence;

import de.householdmanager.application.port.out.MealPlanRepository;
import de.householdmanager.domain.model.MealPlan;
import de.householdmanager.domain.model.MealPlanEntry;
import de.householdmanager.domain.model.PlanStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/**
 * Ausgehender Adapter: setzt den ausgehenden Port {@link MealPlanRepository}
 * auf JPA um — der Plan und seine Abende.
 *
 * <p>Hier — und nur hier — wird zwischen Persistenzmodell und Fachmodell
 * übersetzt. Die Abende hängen über {@code meal_plan_id} am Plan; ihre
 * Kennungen bleiben beim Speichern erhalten, damit die Abhakkennzeichen der
 * Einkaufsliste gültig bleiben.
 */
@Repository
@RequiredArgsConstructor
public class MealPlanRepositoryAdapter implements MealPlanRepository {

    private final MealPlanJpaRepository mealPlanJpaRepository;
    private final MealPlanEntryJpaRepository mealPlanEntryJpaRepository;
    private final Clock clock;

    @Override
    public Optional<MealPlan> findActive(long householdId) {
        return mealPlanJpaRepository.findByHouseholdIdAndStatus(householdId, PlanStatus.ACTIVE)
                .map(this::toDomain);
    }

    @Override
    public Optional<MealPlan> findById(long householdId, long planId) {
        return mealPlanJpaRepository.findByIdAndHouseholdId(planId, householdId).map(this::toDomain);
    }

    @Override
    public MealPlan save(MealPlan plan) {
        MealPlanJpaEntity entity;
        if (plan.id() == null) {
            entity = MealPlanJpaEntity.builder()
                    .householdId(plan.householdId())
                    .status(plan.status())
                    .periodStart(plan.periodStart())
                    .periodEnd(plan.periodEnd())
                    .createdAt(Instant.now(clock))
                    .build();
        } else {
            entity = mealPlanJpaRepository.findById(plan.id())
                    .orElseThrow(() -> new IllegalStateException("Plan nicht gefunden: " + plan.id()));
            entity.setStatus(plan.status());
            entity.setPeriodStart(plan.periodStart());
            entity.setPeriodEnd(plan.periodEnd());
        }
        MealPlanJpaEntity saved = mealPlanJpaRepository.save(entity);
        saveEntries(saved.getId(), saved.getHouseholdId(), plan.entries(), saved.getCreatedAt());
        return toDomain(saved);
    }

    @Override
    public void endActive(long householdId) {
        mealPlanJpaRepository.findByHouseholdIdAndStatus(householdId, PlanStatus.ACTIVE).ifPresent(entity -> {
            entity.setStatus(PlanStatus.ENDED);
            mealPlanJpaRepository.save(entity);
            // Der Flush ist wichtig: der aktive Plan muss beendet sein, bevor
            // der Nachfolger angelegt wird (genau ein aktiver Plan je Haushalt).
            mealPlanJpaRepository.flush();
        });
    }

    // --- Mapping ---------------------------------------------------------------------

    private void saveEntries(Long planId, Long householdId, List<MealPlanEntry> entries, Instant createdAt) {
        List<MealPlanEntryJpaEntity> existing =
                mealPlanEntryJpaRepository.findAllByMealPlanIdOrderByPositionAsc(planId);
        Map<Long, MealPlanEntryJpaEntity> byId = existing.stream()
                .collect(Collectors.toMap(MealPlanEntryJpaEntity::getId, Function.identity()));
        // Eine Kennung darf nicht zweimal vergeben werden: sonst schriebe beide
        // Vorkommen auf dieselbe Zeile und ein Abend verschwände (K1).
        long duplicateIds = entries.stream()
                .map(MealPlanEntry::id)
                .filter(id -> id != null)
                .distinct()
                .count();
        if (duplicateIds < entries.stream().filter(entry -> entry.id() != null).count()) {
            throw new IllegalStateException("Die Kennungen der Abende müssen eindeutig sein.");
        }
        Set<Long> kept = new HashSet<>();
        for (MealPlanEntry entry : entries) {
            MealPlanEntryJpaEntity entity = entry.id() == null ? null : byId.get(entry.id());
            if (entity == null) {
                entity = MealPlanEntryJpaEntity.builder()
                        .householdId(householdId)
                        .mealPlanId(planId)
                        .planDate(entry.planDate())
                        .recipeId(entry.recipeId())
                        .servings(entry.servings())
                        .position(entry.position())
                        .createdAt(createdAt)
                        .build();
            } else {
                entity.setPlanDate(entry.planDate());
                entity.setRecipeId(entry.recipeId());
                entity.setServings(entry.servings());
                entity.setPosition(entry.position());
            }
            kept.add(mealPlanEntryJpaRepository.save(entity).getId());
        }
        for (MealPlanEntryJpaEntity entity : existing) {
            if (!kept.contains(entity.getId())) {
                mealPlanEntryJpaRepository.delete(entity);
            }
        }
    }

    private MealPlan toDomain(MealPlanJpaEntity entity) {
        List<MealPlanEntry> entries = new ArrayList<>();
        for (MealPlanEntryJpaEntity entry : mealPlanEntryJpaRepository
                .findAllByMealPlanIdOrderByPositionAsc(entity.getId())) {
            entries.add(new MealPlanEntry(entry.getId(), entity.getHouseholdId(), entity.getId(),
                    entry.getPlanDate(), entry.getRecipeId(), entry.getServings(), entry.getPosition()));
        }
        return new MealPlan(entity.getId(), entity.getHouseholdId(), entity.getStatus(), entity.getPeriodStart(),
                entity.getPeriodEnd(), entries);
    }
}
