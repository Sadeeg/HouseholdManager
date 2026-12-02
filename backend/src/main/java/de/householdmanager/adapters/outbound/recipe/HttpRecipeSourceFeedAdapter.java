package de.householdmanager.adapters.outbound.recipe;

import de.householdmanager.application.port.out.RecipeSourceFeed;
import de.householdmanager.config.ModelConfig;
import de.householdmanager.domain.model.RecipeImportFailedException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Ausgehender Adapter: liest die Rezeptquelle über HTTP.
 *
 * <p>Der Adapter liefert den <strong>Text</strong> der Seite. Die Auswertung
 * zu Zutaten, Mengen, Abteilungen, Preisen und Hinweisen macht das Modell im
 * selben Aufruf — der Feed kennt keine Fachregel, nur die Quelle.
 *
 * <p>Ist die Quelle nicht lesbar, meldet der Adapter
 * {@link RecipeImportFailedException}: es wird kein Rezept gespeichert
 * (AC7). Die Meldung nennt weder die Adresse noch den Text der Quelle —
 * sie erscheinen nie in der Antwort.
 */
@Component
public class HttpRecipeSourceFeedAdapter implements RecipeSourceFeed {

    /** Skript- und Stilblöcke — ihr Inhalt ist kein Rezepttext. */
    private static final Pattern SCRIPT_OR_STYLE =
            Pattern.compile("(?is)<(script|style|noscript)[^>]*>.*?</\\1>");

    /** Der Titel der Seite, falls sie einen nennt. */
    private static final Pattern TITLE = Pattern.compile("(?is)<title[^>]*>(.*?)</title>");

    /** Jede Marke — sie trennt die Wörter im Fließtext. */
    private static final Pattern TAGS = Pattern.compile("(?is)<[^>]+>");

    /**
     * Der User-Agent des Abrufs.
     *
     * <p>Ohne ihn sendet die JVM „Java/25" — und große Quellen (etwa
     * Wikimedia) lehnen solche Requests mit **403** ab. Der Abruf schlägt
     * dann sofort fehl, obwohl die Seite erreichbar ist. Der Adapter
     * identifies sich deshalb als HouseholdManager; er tarnt sich **nicht**
     * als Browser.
     */
    private static final String USER_AGENT = "HouseholdManager/1.0 (+Rezeptimport; https://github.com/Sadeeg/HouseholdManager)";

    /** Die Entities, die eine Rezeptseite üblicherweise verwendet. */
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private final RestClient http;

    public HttpRecipeSourceFeedAdapter(@Qualifier(ModelConfig.PLANNING_CLIENT) RestClient http) {
        this.http = http;
    }

    @Override
    public SourcePage fetch(String url) {
        String html;
        try {
            html = http.get()
                    .uri(url)
                    .header("User-Agent", USER_AGENT)
                    .accept(MediaType.TEXT_HTML, MediaType.TEXT_PLAIN)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientException failure) {
            throw new RecipeImportFailedException("Die Rezeptquelle konnte nicht gelesen werden.", failure);
        }
        if (html == null || html.isBlank()) {
            throw new RecipeImportFailedException("Die Rezeptquelle enthält keinen Text.");
        }
        return new SourcePage(url, titleOf(html), textOf(html));
    }

    /** Der Titel der Seite — leer, wenn sie keinen nennt. */
    private String titleOf(String html) {
        Matcher matcher = TITLE.matcher(html);
        if (!matcher.find()) {
            return "";
        }
        return WHITESPACE.matcher(matcher.group(1)).replaceAll(" ").trim();
    }

    /**
     * Der Text der Seite: ohne Skripte, ohne Marken, ohne doppelte
     * Leerzeichen. Der Adapter liest — er bewertet nicht.
     */
    private String textOf(String html) {
        String withoutScripts = SCRIPT_OR_STYLE.matcher(html).replaceAll(" ");
        String withoutTags = TAGS.matcher(withoutScripts).replaceAll(" ");
        return WHITESPACE.matcher(withoutTags).replaceAll(" ").trim();
    }
}
