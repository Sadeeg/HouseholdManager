package de.householdmanager.adapters.outbound.persistence;

import de.householdmanager.application.port.out.PantryRepository;
import de.householdmanager.domain.model.PantryMovement;
import de.householdmanager.domain.model.PantryStock;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/**
 * Ausgehender Adapter: setzt den ausgehenden Port {@link PantryRepository} auf
 * JPA um — der Bestand und seine Buchungen.
 */
@Repository
@RequiredArgsConstructor
public class PantryRepositoryAdapter implements PantryRepository {

    private final PantryStockJpaRepository pantryStockJpaRepository;
    private final PantryMovementJpaRepository pantryMovementJpaRepository;

    @Override
    public List<PantryStock> findStocks(long householdId) {
        return pantryStockJpaRepository.findAllByHouseholdIdOrderByNameAsc(householdId).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<PantryStock> findStock(long householdId, long stockId) {
        return pantryStockJpaRepository.findByIdAndHouseholdId(stockId, householdId).map(this::toDomain);
    }

    @Override
    public PantryStock saveStock(PantryStock stock) {
        PantryStockJpaEntity entity;
        if (stock.id() == null) {
            entity = PantryStockJpaEntity.builder()
                    .householdId(stock.householdId())
                    .name(stock.name())
                    .amount(stock.amount())
                    .unit(stock.unit())
                    .updatedAt(stock.updatedAt() == null ? Instant.now() : stock.updatedAt())
                    .createdAt(Instant.now())
                    .build();
        } else {
            entity = pantryStockJpaRepository.findById(stock.id())
                    .orElseThrow(() -> new IllegalStateException("Bestand nicht gefunden: " + stock.id()));
            entity.setName(stock.name());
            entity.setAmount(stock.amount());
            entity.setUnit(stock.unit());
            entity.setUpdatedAt(stock.updatedAt() == null ? Instant.now() : stock.updatedAt());
        }
        return toDomain(pantryStockJpaRepository.save(entity));
    }

    @Override
    public PantryStock addStock(long householdId, String name, String unit, BigDecimal amount, Instant updatedAt) {
        Optional<PantryStockJpaEntity> existing =
                pantryStockJpaRepository.findByHouseholdIdAndNameAndUnit(householdId, name, unit);
        PantryStockJpaEntity entity;
        if (existing.isPresent()) {
            entity = existing.get();
            BigDecimal current = entity.getAmount() == null ? BigDecimal.ZERO : entity.getAmount();
            entity.setAmount(current.add(amount));
            entity.setUpdatedAt(updatedAt == null ? Instant.now() : updatedAt);
        } else {
            entity = PantryStockJpaEntity.builder()
                    .householdId(householdId)
                    .name(name)
                    .amount(amount)
                    .unit(unit == null ? "" : unit)
                    .updatedAt(updatedAt == null ? Instant.now() : updatedAt)
                    .createdAt(Instant.now())
                    .build();
        }
        return toDomain(pantryStockJpaRepository.save(entity));
    }

    @Override
    public PantryMovement addMovement(PantryMovement movement) {
        PantryMovementJpaEntity entity = pantryMovementJpaRepository.save(PantryMovementJpaEntity.builder()
                .householdId(movement.householdId())
                .stockId(movement.stockId())
                .amount(movement.amount())
                .reason(movement.reason())
                .createdAt(movement.createdAt() == null ? Instant.now() : movement.createdAt())
                .build());
        return toDomain(entity);
    }

    // --- Mapping ---------------------------------------------------------------------

    private PantryStock toDomain(PantryStockJpaEntity entity) {
        return new PantryStock(entity.getId(), entity.getHouseholdId(), entity.getName(), entity.getAmount(),
                entity.getUnit(), entity.getUpdatedAt());
    }

    private PantryMovement toDomain(PantryMovementJpaEntity entity) {
        return new PantryMovement(entity.getId(), entity.getHouseholdId(), entity.getStockId(),
                entity.getAmount(), entity.getReason(), entity.getCreatedAt());
    }
}
