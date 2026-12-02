package de.householdmanager.domain.model;

import java.time.Instant;
import java.util.List;

/**
 * Das Rezept im Bestand eines Haushalts.
 *
 * <p>Ein Rezept gehört zu genau einem Haushalt und ist für andere Haushalte
 * unsichtbar (AC5). Es nennt seine Basisportionenzahl (AC4) und — wenn es
 * aus einer Webseite übernommen wurde — seine Quell-URL. Die Quelle ist
 * optional: ein aus dem Gerichtstitel erzeugtes Rezept hat keine (Issue #45).
 * Die Zutaten und die Notizen sind Teil des Rezepts: der Import ist
 * ein Ganzes — ein Rezept entsteht vollständig oder gar nicht.
 *
 * <p>Der Fachkern kennt weder JPA noch Tabellen; die Mengen sind Zahlen mit
 * Einheit ({@code amount}, {@code unit}) — Zutaten ohne Zahl bleiben
 * unverändert. Der Preis ist der Anteilpreis der Zutat je Rezept (Euro).
 */
public record Recipe(
        Long id,
        Long householdId,
        String sourceUrl,
        String title,
        int baseServings,
        int activeMinutes,
        int totalMinutes,
        String sourceHint,
        List<RecipeIngredient> ingredients,
        List<RecipeNote> notes,
        Instant createdAt) {

    /** Die Zutaten in der Reihenfolge des Rezepts. */
    public List<RecipeIngredient> ingredients() {
        return ingredients == null ? List.of() : List.copyOf(ingredients);
    }

    /** Die eigenen Notizen am Rezept. */
    public List<RecipeNote> notes() {
        return notes == null ? List.of() : List.copyOf(notes);
    }

    /**
     * Die Invariante des Rezepts: Titel und Basisportionenzahl sind Pflicht,
     * jede Zutat trägt einen Namen. Die Quell-URL ist <em>optional</em> — ein
     * Rezept, das aus dem Gerichtstitel erzeugt wurde, hat keine Quelle
     * (Issue #45).
     *
     * <p>Die Prüfung sitzt im Fachmodell, damit sie unabhängig von der
     * Anmeldung gilt und der eingehende Adapter sie nicht duplizieren muss.
     *
     * @throws InvalidRecipeException wenn eine Angabe fehlt oder unbrauchbar ist
     */
    public void validate() {
        if (title == null || title.isBlank()) {
            throw new InvalidRecipeException("Ein Titel ist erforderlich.");
        }
        if (baseServings < 1) {
            throw new InvalidRecipeException("Die Basisportionenzahl muss mindestens 1 betragen.");
        }
        for (RecipeIngredient ingredient : ingredients()) {
            if (ingredient.name() == null || ingredient.name().isBlank()) {
                throw new InvalidRecipeException("Eine Zutat braucht einen Namen.");
            }
        }
    }
}
