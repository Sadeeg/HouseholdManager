package de.householdmanager.adapters.outbound.persistence;

import de.householdmanager.application.port.out.MealPlanDraftRepository;
import de.householdmanager.domain.model.DraftStatus;
import de.householdmanager.domain.model.MealPlanDraft;
import de.householdmanager.domain.model.MealPlanDraftEntry;
import de.householdmanager.domain.model.MealPlanDraftViolation;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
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
 * Ausgehender Adapter: setzt den ausgehenden Port
 * {@link MealPlanDraftRepository} auf JPA um — der Entwurf, seine Abende und
 * seine Verstöße.
 *
 * <p>Die Verstöße gehören zum Entwurf: sie werden beim Speichern ersetzt und
 * nicht bei jeder Anzeige neu berechnet. So wirken geänderte Hausregeln erst
 * für neu erzeugte Entwürfe.
 */
@Repository
@RequiredArgsConstructor
public class MealPlanDraftRepositoryAdapter implements MealPlanDraftRepository {

    private final MealPlanDraftJpaRepository mealPlanDraftJpaRepository;
    private final MealPlanDraftEntryJpaRepository mealPlanDraftEntryJpaRepository;
    private final MealPlanDraftViolationJpaRepository mealPlanDraftViolationJpaRepository;
    private final Clock clock;

    @Override
    public List<MealPlanDraft> findOpen(long householdId) {
        return mealPlanDraftJpaRepository
                .findAllByHouseholdIdAndStatusOrderByIdAsc(householdId, DraftStatus.OPEN).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<MealPlanDraft> findByHousehold(long householdId) {
        return mealPlanDraftJpaRepository.findAllByHouseholdIdOrderByIdAsc(householdId).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<MealPlanDraft> findById(long householdId, long draftId) {
        return mealPlanDraftJpaRepository.findByIdAndHouseholdId(draftId, householdId).map(this::toDomain);
    }

    @Override
    public MealPlanDraft save(MealPlanDraft draft) {
        MealPlanDraftJpaEntity entity;
        if (draft.id() == null) {
            entity = MealPlanDraftJpaEntity.builder()
                    .householdId(draft.householdId())
                    .status(draft.status())
                    .periodStart(draft.periodStart())
                    .periodEnd(draft.periodEnd())
                    .planValue(draft.planValue())
                    .netValue(draft.netValue())
                    .createdAt(Instant.now(clock))
                    .build();
        } else {
            entity = mealPlanDraftJpaRepository.findById(draft.id())
                    .orElseThrow(() -> new IllegalStateException("Entwurf nicht gefunden: " + draft.id()));
            entity.setStatus(draft.status());
            entity.setPeriodStart(draft.periodStart());
            entity.setPeriodEnd(draft.periodEnd());
            entity.setPlanValue(draft.planValue());
            entity.setNetValue(draft.netValue());
        }
        MealPlanDraftJpaEntity saved = mealPlanDraftJpaRepository.save(entity);
        saveEntries(saved.getId(), saved.getHouseholdId(), draft.entries(), saved.getCreatedAt());
        saveViolations(saved.getId(), saved.getHouseholdId(), draft.violations(), saved.getCreatedAt());
        return toDomain(saved);
    }

    @Override
    public void delete(long householdId, long draftId) {
        mealPlanDraftJpaRepository.findByIdAndHouseholdId(draftId, householdId)
                .ifPresent(mealPlanDraftJpaRepository::delete);
    }

    @Override
    public boolean existsOpenWithPeriodStart(long householdId, LocalDate periodStart) {
        return mealPlanDraftJpaRepository.existsByHouseholdIdAndStatusAndPeriodStart(householdId,
                DraftStatus.OPEN, periodStart);
    }

    // --- Mapping ---------------------------------------------------------------------

    private void saveEntries(Long draftId, Long householdId, List<MealPlanDraftEntry> entries, Instant createdAt) {
        List<MealPlanDraftEntryJpaEntity> existing =
                mealPlanDraftEntryJpaRepository.findAllByDraftIdOrderByPositionAsc(draftId);
        Map<Long, MealPlanDraftEntryJpaEntity> byId = existing.stream()
                .collect(Collectors.toMap(MealPlanDraftEntryJpaEntity::getId, Function.identity()));
        Set<Long> kept = new HashSet<>();
        for (MealPlanDraftEntry entry : entries) {
            MealPlanDraftEntryJpaEntity entity = entry.id() == null ? null : byId.get(entry.id());
            if (entity == null) {
                entity = MealPlanDraftEntryJpaEntity.builder()
                        .householdId(householdId)
                        .draftId(draftId)
                        .planDate(entry.planDate())
                        .recipeId(entry.recipeId())
                        .proposedTitle(entry.proposedTitle())
                        .proposedSourceUrl(entry.proposedSourceUrl())
                        .servings(entry.servings())
                        .position(entry.position())
                        .createdAt(createdAt)
                        .build();
            } else {
                entity.setPlanDate(entry.planDate());
                entity.setRecipeId(entry.recipeId());
                entity.setProposedTitle(entry.proposedTitle());
                entity.setProposedSourceUrl(entry.proposedSourceUrl());
                entity.setServings(entry.servings());
                entity.setPosition(entry.position());
            }
            kept.add(mealPlanDraftEntryJpaRepository.save(entity).getId());
        }
        for (MealPlanDraftEntryJpaEntity entity : existing) {
            if (!kept.contains(entity.getId())) {
                mealPlanDraftEntryJpaRepository.delete(entity);
            }
        }
    }

    private void saveViolations(Long draftId, Long householdId, List<MealPlanDraftViolation> violations,
            Instant createdAt) {
        List<MealPlanDraftViolationJpaEntity> existing =
                mealPlanDraftViolationJpaRepository.findAllByDraftIdOrderByIdAsc(draftId);
        mealPlanDraftViolationJpaRepository.deleteAll(existing);
        for (MealPlanDraftViolation violation : violations) {
            mealPlanDraftViolationJpaRepository.save(MealPlanDraftViolationJpaEntity.builder()
                    .householdId(householdId)
                    .draftId(draftId)
                    .ruleType(violation.ruleType())
                    .message(violation.message())
                    .createdAt(createdAt)
                    .build());
        }
    }

    private MealPlanDraft toDomain(MealPlanDraftJpaEntity entity) {
        List<MealPlanDraftEntry> entries = new ArrayList<>();
        for (MealPlanDraftEntryJpaEntity entry : mealPlanDraftEntryJpaRepository
                .findAllByDraftIdOrderByPositionAsc(entity.getId())) {
            entries.add(new MealPlanDraftEntry(entry.getId(), entity.getHouseholdId(), entity.getId(),
                    entry.getPlanDate(), entry.getRecipeId(), entry.getProposedTitle(),
                    entry.getProposedSourceUrl(), entry.getServings(), entry.getPosition()));
        }
        List<MealPlanDraftViolation> violations = new ArrayList<>();
        for (MealPlanDraftViolationJpaEntity violation : mealPlanDraftViolationJpaRepository
                .findAllByDraftIdOrderByIdAsc(entity.getId())) {
            violations.add(new MealPlanDraftViolation(violation.getId(), entity.getHouseholdId(),
                    entity.getId(), violation.getRuleType(), violation.getMessage()));
        }
        return new MealPlanDraft(entity.getId(), entity.getHouseholdId(), entity.getStatus(),
                entity.getPeriodStart(), entity.getPeriodEnd(), entity.getPlanValue(), entity.getNetValue(),
                entries, violations);
    }
}
