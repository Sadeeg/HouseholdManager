package de.householdmanager.application.port.out;

import de.householdmanager.domain.model.PantryMovement;
import de.householdmanager.domain.model.PantryStock;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Ausgehender Port: der Vorratsbestand eines Haushalts.
 *
 * <p>Je Haushalt gibt es einen Bestand je (Name, Einheit). Der Zugang läuft
 * über {@code addStock} (Hinzufügen des vorhandenen Bestands), die Korrektur
 * über {@code saveStock}.
 *
 * <p>Implementierung: {@code adapters.outbound.persistence.PantryRepositoryAdapter}.
 */
public interface PantryRepository {

    /** Der Vorratsbestand des Haushalts. */
    List<PantryStock> findStocks(long householdId);

    /** Ein Bestandsartikel des Haushalts. */
    Optional<PantryStock> findStock(long householdId, long stockId);

    /** Legt einen Bestandsartikel an oder setzt seinen Bestand. */
    PantryStock saveStock(PantryStock stock);

    /** Erhöht den Bestand je (Name, Einheit) — legt ihn an, wenn er fehlt. */
    PantryStock addStock(long householdId, String name, String unit, BigDecimal amount, Instant updatedAt);

    /** Schreibt eine Bestandsbuchung. */
    PantryMovement addMovement(PantryMovement movement);
}
