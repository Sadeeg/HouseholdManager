package de.householdmanager.adapters.outbound.persistence;

import de.householdmanager.application.port.out.ShoppingListRepository;
import de.householdmanager.domain.model.ShoppingListItem;
import de.householdmanager.domain.model.ShoppingListState;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/**
 * Ausgehender Adapter: setzt den ausgehenden Port
 * {@link ShoppingListRepository} auf JPA um — die eigenen Artikel und die
 * Abhakkennzeichen.
 */
@Repository
@RequiredArgsConstructor
public class ShoppingListRepositoryAdapter implements ShoppingListRepository {

    private final ShoppingListItemJpaRepository shoppingListItemJpaRepository;
    private final ShoppingListStateJpaRepository shoppingListStateJpaRepository;

    @Override
    public List<ShoppingListItem> findOwnItems(long householdId) {
        return shoppingListItemJpaRepository.findAllByHouseholdIdOrderByIdAsc(householdId).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public ShoppingListItem addOwnItem(long householdId, ShoppingListItem item) {
        ShoppingListItemJpaEntity entity = shoppingListItemJpaRepository.save(ShoppingListItemJpaEntity.builder()
                .householdId(householdId)
                .name(item.name())
                .amount(item.amount())
                .unit(item.unit())
                .price(item.price())
                .category(item.category())
                .checked(item.checked())
                .checkedAt(item.checkedAt())
                .createdAt(item.createdAt() == null ? Instant.now() : item.createdAt())
                .build());
        return toDomain(entity);
    }

    @Override
    public void deleteOwnItem(long householdId, long itemId) {
        shoppingListItemJpaRepository.findByIdAndHouseholdId(itemId, householdId)
                .ifPresent(shoppingListItemJpaRepository::delete);
    }

    @Override
    public void markOwnItemChecked(long householdId, long itemId, boolean checked, Instant checkedAt) {
        shoppingListItemJpaRepository.findByIdAndHouseholdId(itemId, householdId).ifPresent(entity -> {
            entity.setChecked(checked);
            entity.setCheckedAt(checked ? checkedAt : null);
            shoppingListItemJpaRepository.save(entity);
        });
    }

    @Override
    public List<ShoppingListState> findStates(long householdId, LocalDate periodStart) {
        if (periodStart == null) {
            return List.of();
        }
        return shoppingListStateJpaRepository
                .findAllByHouseholdIdAndPeriodStartOrderByIdAsc(householdId, periodStart).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public ShoppingListState saveState(ShoppingListState state) {
        ShoppingListStateJpaEntity entity = shoppingListStateJpaRepository.save(ShoppingListStateJpaEntity.builder()
                .householdId(state.householdId())
                .periodStart(state.periodStart())
                .planEntryId(state.planEntryId())
                .ingredientId(state.ingredientId())
                .boughtAmount(state.boughtAmount())
                .boughtAt(state.boughtAt())
                .createdAt(Instant.now())
                .build());
        return toDomain(entity);
    }

    // --- Mapping ---------------------------------------------------------------------

    private ShoppingListItem toDomain(ShoppingListItemJpaEntity entity) {
        return new ShoppingListItem(entity.getId(), entity.getHouseholdId(), entity.getName(),
                entity.getAmount(), entity.getUnit(), entity.getPrice(), entity.getCategory(),
                entity.isChecked(), entity.getCheckedAt(), entity.getCreatedAt());
    }

    private ShoppingListState toDomain(ShoppingListStateJpaEntity entity) {
        return new ShoppingListState(entity.getId(), entity.getHouseholdId(), entity.getPeriodStart(),
                entity.getPlanEntryId(), entity.getIngredientId(), entity.getBoughtAmount(),
                entity.getBoughtAt());
    }
}
