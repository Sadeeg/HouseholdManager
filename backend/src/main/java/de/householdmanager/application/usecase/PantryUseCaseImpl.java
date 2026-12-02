package de.householdmanager.application.usecase;

import de.householdmanager.application.port.in.MembershipUseCase;
import de.householdmanager.application.port.in.PantryUseCase;
import de.householdmanager.application.port.out.PantryRepository;
import de.householdmanager.domain.model.InvalidShoppingListItemException;
import de.householdmanager.domain.model.PantryMovement;
import de.householdmanager.domain.model.PantryMovementReason;
import de.householdmanager.domain.model.PantryStock;
import de.householdmanager.domain.model.PantryStockExceededException;
import de.householdmanager.domain.model.PantryStockNotFoundException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use Case „Vorratsbestand" — Lesen, Verbrauchen und Korrigieren.
 *
 * <p>Der Bestand verändert sich nur über Abhaken, Verbrauchsbuchung und
 * Korrektur. Eine Verbrauchsbuchung, die mehr abbucht als vorhanden ist, wird
 * abgelehnt und benannt (AC49).
 */
@Service
@RequiredArgsConstructor
public class PantryUseCaseImpl implements PantryUseCase {

    private final PantryRepository pantryRepository;
    private final MembershipUseCase membershipUseCase;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<PantryStockView> listStocks(String userId, long householdId) {
        membershipUseCase.requireMembership(householdId, userId);
        return pantryRepository.findStocks(householdId).stream().map(this::toView).toList();
    }

    @Override
    @Transactional
    public PantryStockView addStock(String userId, long householdId, StockCommand command) {
        membershipUseCase.requireMembership(householdId, userId);
        if (command == null || command.name() == null || command.name().isBlank()) {
            throw new InvalidShoppingListItemException("Ein Bestandsartikel braucht eine Bezeichnung.");
        }
        BigDecimal amount = command.amount() == null ? BigDecimal.ZERO : command.amount();
        if (amount.signum() < 0) {
            // Der Bestand wird nie negativ — auch nicht beim Hinzufügen.
            throw new InvalidShoppingListItemException("Die Menge darf nicht negativ sein.");
        }
        Instant now = Instant.now(clock);
        PantryStock stock = pantryRepository.addStock(householdId, command.name().trim(),
                command.unit() == null ? "" : command.unit().trim(), amount, now);
        if (amount.signum() != 0) {
            pantryRepository.addMovement(new PantryMovement(null, householdId, stock.id(), amount,
                    PantryMovementReason.CORRECTED, now));
        }
        return toView(stock);
    }

    @Override
    @Transactional
    public PantryStockView correctStock(String userId, long householdId, long stockId, BigDecimal amount) {
        membershipUseCase.requireMembership(householdId, userId);
        PantryStock stock = requireStock(householdId, stockId);
        BigDecimal corrected = amount == null ? BigDecimal.ZERO : amount;
        if (corrected.signum() < 0) {
            throw new InvalidShoppingListItemException("Der Bestand darf nicht negativ werden.");
        }
        Instant now = Instant.now(clock);
        BigDecimal difference = corrected.subtract(stock.amount() == null ? BigDecimal.ZERO : stock.amount());
        PantryStock saved = pantryRepository.saveStock(new PantryStock(stock.id(), householdId, stock.name(),
                corrected, stock.unit(), now));
        if (difference.signum() != 0) {
            pantryRepository.addMovement(new PantryMovement(null, householdId, saved.id(), difference,
                    PantryMovementReason.CORRECTED, now));
        }
        return toView(saved);
    }

    @Override
    @Transactional
    public void consume(String userId, long householdId, long stockId, BigDecimal amount) {
        membershipUseCase.requireMembership(householdId, userId);
        PantryStock stock = requireStock(householdId, stockId);
        BigDecimal consumed = amount == null ? BigDecimal.ZERO : amount;
        if (consumed.signum() < 0) {
            throw new InvalidShoppingListItemException("Die Verbrauchsmenge darf nicht negativ sein.");
        }
        BigDecimal available = stock.amount() == null ? BigDecimal.ZERO : stock.amount();
        if (consumed.compareTo(available) > 0) {
            // Der Artikel wird benannt — der Nutzer sieht, welcher Bestand zu klein ist (AC49).
            throw new PantryStockExceededException("Der Bestand von '" + stock.name() + "' reicht nicht: "
                    + available.toPlainString() + " " + (stock.unit() == null ? "" : stock.unit())
                    + " vorhanden, " + consumed.toPlainString() + " abzubuchen.");
        }
        Instant now = Instant.now(clock);
        PantryStock saved = pantryRepository.saveStock(new PantryStock(stock.id(), householdId, stock.name(),
                available.subtract(consumed), stock.unit(), now));
        pantryRepository.addMovement(new PantryMovement(null, householdId, saved.id(), consumed.negate(),
                PantryMovementReason.CONSUMED, now));
    }

    private PantryStock requireStock(long householdId, long stockId) {
        return pantryRepository.findStock(householdId, stockId)
                .orElseThrow(() -> new PantryStockNotFoundException("Der Bestandsartikel existiert nicht."));
    }

    private PantryStockView toView(PantryStock stock) {
        return new PantryStockView(stock.id(), stock.name(), stock.amount(), stock.unit(), stock.updatedAt());
    }
}
