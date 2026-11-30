package de.householdmanager.application.port.out;

/**
 * Ausgehender Port: die Rezeptquelle im Internet (Issue #38).
 *
 * <p>Die Anwendung weiß nicht, wie eine Quelle gelesen wird — der Adapter
 * entscheidet (HTTP). Die Anwendung gibt die Adresse vor und bekommt den
 * Text der Seite; die Auswertung zu Zutaten, Mengen und Abteilungen macht
 * das Modell, nicht der Feed.
 *
 * <p>Ist die Quelle nicht lesbar, meldet der Adapter
 * {@code RecipeImportFailedException} — es wird kein Rezept gespeichert
 * (AC7).
 *
 * <p>Implementierung: {@code adapters.outbound.recipe.HttpRecipeSourceFeedAdapter}.
 */
public interface RecipeSourceFeed {

    /** Die gelesene Quelle: Adresse, Seitentitel (kann leer sein) und der Text. */
    record SourcePage(String url, String title, String text) {
    }

    /** Liest die Seite hinter der Adresse. */
    SourcePage fetch(String url);
}
