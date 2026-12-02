package de.householdmanager.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.householdmanager.domain.model.InvalidShoppingListItemException;
import de.householdmanager.domain.model.PantryMovementReason;
import de.householdmanager.domain.model.PantryStock;
import de.householdmanager.domain.model.PantryStockExceededException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Test des Use Cases gegen ausgehende Ports — ohne Spring, ohne Datenbank.
 *
 * <p>Belegt: AC48 (die Verbrauchsbuchung senkt den Bestand) und AC49 (eine
 * Buchung über den Bestand hinaus wird abgelehnt und benannt).
 */
class PantryUseCaseImplTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:15:30Z");
    private static final long HOUSEHOLD = 1L;
    private static final String MEMBER = "alice";

    private PlanningFakes.Pantry pantry;
    private PantryUseCaseImpl useCase;

    @BeforeEach
    void setUp() {
        pantry = new PlanningFakes.Pantry();
        useCase = new PantryUseCaseImpl(pantry, new PlanningFakes.Members(MEMBER),
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
    }

    @Test
    void consume_lowersTheStock() {
        PantryStock stock = pantry.addStock(HOUSEHOLD, "Kartoffeln", "kg", new BigDecimal("2.0"), FIXED_NOW);

        useCase.consume(MEMBER, HOUSEHOLD, stock.id(), new BigDecimal("0.5"));

        assertThat(pantry.findStock(HOUSEHOLD, stock.id()).orElseThrow().amount())
                .isEqualByComparingTo("1.5");
        assertThat(pantry.movements()).hasSize(1);
        assertThat(pantry.movements().get(0).reason()).isEqualTo(PantryMovementReason.CONSUMED);
        assertThat(pantry.movements().get(0).amount()).isEqualByComparingTo("-0.5");
    }

    @Test
    void consume_beyondTheStock_isRejectedAndNamesTheArticle() {
        PantryStock stock = pantry.addStock(HOUSEHOLD, "Kartoffeln", "kg", new BigDecimal("0.5"), FIXED_NOW);

        assertThatThrownBy(() -> useCase.consume(MEMBER, HOUSEHOLD, stock.id(), new BigDecimal("2.0")))
                .isInstanceOf(PantryStockExceededException.class)
                .hasMessageContaining("Kartoffeln");

        assertThat(pantry.findStock(HOUSEHOLD, stock.id()).orElseThrow().amount())
                .isEqualByComparingTo("0.5");
    }

    @Test
    void addStock_raisesTheStockAndKeepsTheArticle() {
        useCase.addStock(MEMBER, HOUSEHOLD, new de.householdmanager.application.port.in.PantryUseCase
                .StockCommand("Kartoffeln", new BigDecimal("2.0"), "kg"));

        assertThat(pantry.findStocks(HOUSEHOLD)).hasSize(1);
        assertThat(pantry.findStocks(HOUSEHOLD).get(0).amount()).isEqualByComparingTo("2.0");
    }

    /**
     * Eine negative Menge ist auch beim Hinzufügen unzulässig — der Bestand
     * darf nie negativ werden.
     */
    @Test
    void addStock_withANegativeAmount_isRejected() {
        assertThatThrownBy(() -> useCase.addStock(MEMBER, HOUSEHOLD,
                new de.householdmanager.application.port.in.PantryUseCase.StockCommand("Kartoffeln",
                        new BigDecimal("-1.0"), "kg")))
                .isInstanceOf(InvalidShoppingListItemException.class)
                .hasMessageContaining("negativ");

        // Es entsteht kein Bestand.
        assertThat(pantry.findStocks(HOUSEHOLD)).isEmpty();
    }

    @Test
    void correctStock_setsTheAmount() {
        PantryStock stock = pantry.addStock(HOUSEHOLD, "Kartoffeln", "kg", new BigDecimal("2.0"), FIXED_NOW);

        useCase.correctStock(MEMBER, HOUSEHOLD, stock.id(), new BigDecimal("1.0"));

        assertThat(pantry.findStock(HOUSEHOLD, stock.id()).orElseThrow().amount())
                .isEqualByComparingTo("1.0");
        assertThat(pantry.movements().get(0).reason()).isEqualTo(PantryMovementReason.CORRECTED);
    }

    /**
     * Eine negative Sollmenge ist unzulässig — der Bestand darf nicht negativ
     * werden, und der Artikel wird dabei benannt (K3).
     */
    @Test
    void correctStock_withANegativeAmount_isRejectedAndNamesTheArticle() {
        PantryStock stock = pantry.addStock(HOUSEHOLD, "Kartoffeln", "kg", new BigDecimal("2.0"), FIXED_NOW);

        assertThatThrownBy(() -> useCase.correctStock(MEMBER, HOUSEHOLD, stock.id(),
                new BigDecimal("-1.0")))
                .isInstanceOf(InvalidShoppingListItemException.class)
                .hasMessageContaining("negativ");

        // Der Bestand bleibt unverändert.
        assertThat(pantry.findStock(HOUSEHOLD, stock.id()).orElseThrow().amount())
                .isEqualByComparingTo("2.0");
    }
}
