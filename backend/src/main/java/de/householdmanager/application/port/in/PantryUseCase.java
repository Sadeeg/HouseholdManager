package de.householdmanager.application.port.in;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Eingehender Port: der Vorratsbestand eines Haushalts (Issue #38, Phase 2).
 *
 * <p>Der Bestand verändert sich nur über Abhaken, Verbrauchsbuchung und
 * Korrektur. Eine Verbrauchsbuchung, die mehr abbucht als vorhanden ist, wird
 * abgelehnt und benannt (AC49).
 *
 * <p>Implementierung: {@code application.usecase.PantryUseCaseImpl}.
 */
public interface PantryUseCase {

    /** Ein Bestandsartikel. */
    record PantryStockView(Long id, String name, BigDecimal amount, String unit, Instant updatedAt) {
    }

    /** Der gewünschte Bestand — ohne Bezeichnung wird er abgelehnt. */
    record StockCommand(String name, BigDecimal amount, String unit) {
    }

    /** Der Vorratsbestand des Haushalts (AC47). */
    List<PantryStockView> listStocks(String userId, long householdId);

    /** Legt einen Bestandsartikel an oder erhöht ihn. */
    PantryStockView addStock(String userId, long householdId, StockCommand command);

    /** Korrigiert den Bestand eines Artikels von Hand. */
    PantryStockView correctStock(String userId, long householdId, long stockId, BigDecimal amount);

    /** Bucht einen Verbrauch — der Bestand sinkt (AC48). */
    void consume(String userId, long householdId, long stockId, BigDecimal amount);
}
