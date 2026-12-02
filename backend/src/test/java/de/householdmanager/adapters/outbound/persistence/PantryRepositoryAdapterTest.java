package de.householdmanager.adapters.outbound.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import de.householdmanager.config.ClockConfig;
import de.householdmanager.domain.model.PantryMovement;
import de.householdmanager.domain.model.PantryMovementReason;
import de.householdmanager.domain.model.PantryStock;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Test des ausgehenden Adapters gegen eine echte PostgreSQL-Instanz
 * (Testcontainers). Prüft das Mapping von Bestand und Buchungen.
 */
@DataJpaTest
@Import({PantryRepositoryAdapter.class, ClockConfig.class})
@ImportTestcontainers
class PantryRepositoryAdapterTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private PantryRepositoryAdapter adapter;

    @Autowired
    private HouseholdJpaRepository householdJpaRepository;

    @Autowired
    private JdbcTemplate jdbc;

    private long household;

    @BeforeEach
    void giveHousehold() {
        household = householdJpaRepository.save(HouseholdJpaEntity.builder()
                .name("Haushalt A")
                .createdAt(Instant.parse("2026-01-01T00:00:00Z"))
                .createdBy("alice")
                .build()).getId();
    }

    @Test
    void addStock_createsTheStock() {
        PantryStock saved = adapter.addStock(household, "Kartoffeln", "kg", new BigDecimal("2.0"),
                Instant.parse("2026-03-01T09:00:00Z"));

        assertThat(saved.id()).isNotNull();
        assertThat(adapter.findStocks(household)).hasSize(1);
        assertThat(adapter.findStock(household, saved.id()).orElseThrow().amount())
                .isEqualByComparingTo("2.0");
    }

    @Test
    void addStock_raisesTheExistingStock() {
        adapter.addStock(household, "Kartoffeln", "kg", new BigDecimal("2.0"),
                Instant.parse("2026-03-01T09:00:00Z"));

        PantryStock raised = adapter.addStock(household, "Kartoffeln", "kg", new BigDecimal("0.5"),
                Instant.parse("2026-03-02T09:00:00Z"));

        assertThat(adapter.findStocks(household)).hasSize(1);
        assertThat(raised.amount()).isEqualByComparingTo("2.5");
    }

    @Test
    void saveStock_setsTheAmount() {
        PantryStock saved = adapter.addStock(household, "Kartoffeln", "kg", new BigDecimal("2.0"),
                Instant.parse("2026-03-01T09:00:00Z"));

        PantryStock corrected = adapter.saveStock(new PantryStock(saved.id(), household, "Kartoffeln",
                new BigDecimal("1.0"), "kg", Instant.parse("2026-03-03T09:00:00Z")));

        assertThat(corrected.amount()).isEqualByComparingTo("1.0");
        assertThat(adapter.findStock(household, saved.id()).orElseThrow().amount())
                .isEqualByComparingTo("1.0");
    }

    @Test
    void addMovement_writesTheMovement() {
        PantryStock stock = adapter.addStock(household, "Kartoffeln", "kg", new BigDecimal("2.0"),
                Instant.parse("2026-03-01T09:00:00Z"));

        PantryMovement movement = adapter.addMovement(new PantryMovement(null, household, stock.id(),
                new BigDecimal("-0.5"), PantryMovementReason.CONSUMED,
                Instant.parse("2026-03-02T09:00:00Z")));

        assertThat(movement.id()).isNotNull();
        Integer count = jdbc.queryForObject("SELECT count(*) FROM pantry_movement WHERE stock_id = ?",
                Integer.class, stock.id());
        assertThat(count).isEqualTo(1);
    }

    @Test
    void findStocks_isScopedToTheHousehold() {
        adapter.addStock(household, "Kartoffeln", "kg", new BigDecimal("2.0"),
                Instant.parse("2026-03-01T09:00:00Z"));

        long other = householdJpaRepository.save(HouseholdJpaEntity.builder()
                .name("Haushalt B")
                .createdAt(Instant.parse("2026-01-01T00:00:00Z"))
                .createdBy("bob")
                .build()).getId();
        adapter.addStock(other, "Kartoffeln", "kg", new BigDecimal("5.0"),
                Instant.parse("2026-03-01T09:00:00Z"));

        assertThat(adapter.findStocks(household)).hasSize(1);
        assertThat(adapter.findStocks(household).get(0).amount()).isEqualByComparingTo("2.0");
    }
}
