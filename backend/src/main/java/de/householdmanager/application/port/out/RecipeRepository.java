package de.householdmanager.application.port.out;

import de.householdmanager.domain.model.Recipe;
import de.householdmanager.domain.model.RecipeNote;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Ausgehender Port: der Rezeptbestand eines Haushalts.
 *
 * <p>Die Anwendung weiß nicht, wie die Rezepte gespeichert werden — der
 * Adapter entscheidet (JPA). Jede Abfrage ist auf einen Haushalt bezogen:
 * ein Rezept eines anderen Haushalts ist unsichtbar (AC5).
 *
 * <p>Implementierung: {@code adapters.outbound.persistence.RecipeRepositoryAdapter}.
 */
public interface RecipeRepository {

    /** Das Rezept eines Haushalts (leer, wenn es dem Haushalt nicht gehört). */
    Optional<Recipe> findById(long householdId, long recipeId);

    /** Alle Rezepte des Haushalts, mit Zutaten und Notizen. */
    List<Recipe> findByHousehold(long householdId);

    /** Gibt es im Haushalt bereits ein Rezept mit dieser Quell-URL? (AC8) */
    boolean existsBySourceUrl(long householdId, String sourceUrl);

    /**
     * Das Rezept des Haushalts mit dieser Quell-URL (leer, wenn es keins
     * gibt).
     *
     * <p>Der Entwurf verknüpft ein vorhandenes Rezept, statt ein zweites
     * anzulegen (Issue #45).
     */
    Optional<Recipe> findBySourceUrl(long householdId, String sourceUrl);

    /**
     * Speichert ein Rezept mit seinen Zutaten und Notizen — vollständig oder
     * gar nicht.
     */
    Recipe save(Recipe recipe);

    /**
     * Steht das Rezept in einem aktiven Plan oder in einem offenen Entwurf?
     *
     * <p>Solange das Rezept dort vorkommt, ist das Löschen gesperrt
     * (AC51). Der Adapter entscheidet, wie er das prüft — die Anwendung
     * kennt die Tabellen nicht.
     */
    boolean isUsedInActivePlanOrOpenDraft(long householdId, long recipeId);

    /** Löscht ein Rezept (die Notizen und Zutaten mit). */
    void delete(long householdId, long recipeId);

    /** Schreibt eine Notiz zum Rezept und gibt die gespeicherte Notiz zurück. */
    RecipeNote addNote(long householdId, long recipeId, String text, Instant createdAt);
}
