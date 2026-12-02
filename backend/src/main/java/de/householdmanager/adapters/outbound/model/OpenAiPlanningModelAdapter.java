package de.householdmanager.adapters.outbound.model;

import de.householdmanager.application.port.out.PlanningModel;
import de.householdmanager.application.port.out.PlanningModel.CandidateRecipe;
import de.householdmanager.application.port.out.PlanningModel.PlanProposal;
import de.householdmanager.application.port.out.PlanningModel.PlanRequest;
import de.householdmanager.application.port.out.PlanningModel.ProposedIngredient;
import de.householdmanager.application.port.out.PlanningModel.ProposedMeal;
import de.householdmanager.application.port.out.PlanningModel.RecipeExtractionRequest;
import de.householdmanager.application.port.out.PlanningModel.RecipeProposal;
import de.householdmanager.config.ModelConfig;
import de.householdmanager.domain.model.HouseholdRule;
import de.householdmanager.domain.model.ModelUnavailableException;
import de.householdmanager.domain.model.RecipeCategory;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Ausgehender Adapter: spricht einen OpenAI-kompatiblen Chat-Endpunkt an.
 *
 * <p>Der Adapter kennt den Anbieter, nicht die Anwendung: die Anwendung
 * fragt {@link PlanningModel} und prüft das Ergebnis selbst. Das Modell
 * <em>vorschlägt</em> — die Anwendung entscheidet, was daraus wird.
 *
 * <p>Ohne hinterlegten Schlüssel oder Endpunkt gibt es keinen Modellzugang:
 * der Adapter meldet {@link ModelUnavailableException} (503). Die
 * Modellantwort erscheint nie in der Fehlermeldung — sie kann den Quelltext
 * enthalten.
 *
 * <p>Der Aufruf passiert außerhalb der schreibenden Transaktion (Aufruf durch
 * die Anwendung): ein langer Modellaufruf darf keine Datenbanktransaktion
 * offen halten.
 *
 * <p><strong>Ein Aufruf zur Zeit.</strong> Das Modell verarbeitet nur einen
 * Request gleichzeitig (lokaler Modellserver). Zwei gleichzeitige Aufrufe
 * überlasten ihn: der Server antwortet mit einem Verbindungsabbruch oder
 * hält den zweiten Aufruf in seiner Warteschlange, bis die Zeitgrenze
 * überschritten ist — beides meldete die Anwendung als „das Modell ist nicht
 * erreichbar". Der Adapter führt die Aufrufe deshalb **nacheinander** aus:
 * ein zweiter Aufruf wartet, statt den Server zu überlasten. Die Wartezeit
 * zählt nicht gegen die Zeitgrenze des Aufrufs — die beginnt erst, wenn der
 * Server an der Reihe ist.
 */
@Slf4j
@Component
public class OpenAiPlanningModelAdapter implements PlanningModel {

    /** Der Auftrag an das Modell: das Rezept aus der Quelle ableiten. */
    private static final String EXTRACTION_SYSTEM_PROMPT = """
            Du bist ein Rezeptassistent. Extrahiere aus dem angegebenen Quelltext \
            ein Rezept. Antworte ausschließlich mit einem JSON-Objekt dieser Form:
            {"title":"...","baseServings":4,"activeMinutes":20,"totalMinutes":45,
             "sourceHint":"...","hints":["..."],
             "ingredients":[{"name":"...","amount":200,"unit":"g","note":"...",
               "price":2.5,"category":"PRODUCE"}]}
            Die Abteilung category ist eine von: PRODUCE, MEAT, SEAFOOD, \
            DAIRY_EGGS, GROCERIES, DRINKS, SPICES_PANTRY. Fehlt eine Angabe, \
            lass sie weg (nicht 0).""";

    /**
     * Der Auftrag an das Modell: ein Rezept zum genannten Gericht erfinden —
     * ohne Quelle (Issue #45).
     */
    private static final String COMPOSITION_SYSTEM_PROMPT = """
            Du bist ein Rezeptassistent. Erfinde ein Rezept für das genannte \
            Gericht. Antworte ausschließlich mit einem JSON-Objekt dieser Form:
            {"title":"...","baseServings":4,"activeMinutes":20,"totalMinutes":45,
             "sourceHint":"...","hints":["..."],
             "ingredients":[{"name":"...","amount":200,"unit":"g","note":"...",
               "price":2.5,"category":"PRODUCE"}]}
            Die Abteilung category ist eine von: PRODUCE, MEAT, SEAFOOD, \
            DAIRY_EGGS, GROCERIES, DRINKS, SPICES_PANTRY. Fehlt eine Angabe, \
            lass sie weg (nicht 0). Nenne für jede Zutat eine Menge, eine \
            Einheit, einen Preis und eine Abteilung.""";

    /** Der Auftrag an das Modell: einen Wochenplan vorschlagen. */
    private static final String PLAN_SYSTEM_PROMPT = """
            Du bist ein Essensplaner. Schlage für die sieben Abende je ein \
            Gericht vor. Antworte ausschließlich mit einem JSON-Objekt:
            {"meals":[{"title":"...","recipeId":null,"sourceUrl":null,"servings":4}]}
            Verwende nach Möglichkeit die recipeId aus der Kandidatenliste; \
            schlage sonst ein neues Gericht mit sourceUrl vor. Beachte die \
            genannten Hausregeln. Wenn Verstöße genannt sind, bessere nach.""";
    private final RestClient http;
    private final ModelConfig.ModelSettings settings;
    private final ObjectMapper mapper;

    /**
     * Der Modelldurchlass: nur ein Aufruf zur Zeit (siehe der Hinweis der
     * Klasse). Ein zweiter Aufruf wartet auf das Permit — die Wartezeit
     * zählt nicht gegen die Zeitgrenze des Aufrufs.
     */
    private final Semaphore modelAccess = new Semaphore(1);

    public OpenAiPlanningModelAdapter(
            @Qualifier(ModelConfig.PLANNING_CLIENT) RestClient http,
            ModelConfig.ModelSettings settings,
            ObjectMapper mapper) {
        this.http = http;
        this.settings = settings;
        this.mapper = mapper;
    }

    @Override
    public RecipeProposal proposeRecipe(RecipeExtractionRequest request) {
        requireModelAccess();
        JsonNode root = ask(EXTRACTION_SYSTEM_PROMPT,
                "Quelle: " + request.sourceUrl() + "\n\n" + request.sourceText());
        return proposalOf(root);
    }

    /**
     * Der Auftrag, ein Rezept zu erfinden: kein Quelltext, nur der Titel des
     * Gerichts. Die Antwort wird wie die der Extraktion gelesen — dasselbe
     * JSON, dieselben Felder (Issue #45).
     */
    @Override
    public RecipeProposal composeRecipe(String dishTitle) {
        requireModelAccess();
        JsonNode root = ask(COMPOSITION_SYSTEM_PROMPT, "Gericht: " + dishTitle);
        return proposalOf(root);
    }

    /** Der Vorschlag aus der Modellantwort. */
    private RecipeProposal proposalOf(JsonNode root) {
        return new RecipeProposal(
                text(root, "title"),
                integer(root, "baseServings"),
                integer(root, "activeMinutes"),
                integer(root, "totalMinutes"),
                text(root, "sourceHint"),
                ingredients(root.path("ingredients")),
                strings(root.path("hints")));
    }

    @Override
    public PlanProposal proposePlan(PlanRequest request) {
        requireModelAccess();
        JsonNode root = ask(PLAN_SYSTEM_PROMPT, planBrief(request));
        List<ProposedMeal> meals = new ArrayList<>();
        for (JsonNode meal : root.path("meals")) {
            meals.add(new ProposedMeal(text(meal, "title"),
                    meal.path("recipeId").isNumber() ? meal.path("recipeId").asLong() : null,
                    text(meal, "sourceUrl"),
                    integer(meal, "servings")));
        }
        return new PlanProposal(List.copyOf(meals));
    }

    // --- Aufruf ------------------------------------------------------------------------

    /**
     * Ohne hinterlegten Schlüssel gibt es keinen Modellzugang. Die Funktionen,
     * die das Modell brauchen, melden dann 503 — sie erfinden keinen Vorschlag.
     */
    private void requireModelAccess() {
        if (!settings.isConfigured()) {
            throw new ModelUnavailableException(
                    "Es ist kein Modellzugang hinterlegt — die Funktion ist gesperrt.");
        }
    }

    /**
     * Der Aufruf beim Modell.
     *
     * <p>Ein OpenAI-kompatibler Endpunkt liefert die Antwort als Text in
     * {@code choices[0].message.content}; manche Endpunkte liefern das JSON
     * direkt. Beides wird gelesen. Der Fehler der Verbindung wird als
     * {@link ModelUnavailableException} gemeldet — ohne Adresse und ohne
     * Modellantwort in der Meldung.
     *
     * <p>Die Meldung unterscheidet die Fälle: eine Zeitüberschreitung und ein
     * Ausfall sind verschiedene Ursachen — der Nutzer soll sie unterscheiden
     * können.
     */
    private JsonNode ask(String systemPrompt, String userPrompt) {
        requireModelAccess();
        acquireModelAccess();
        try {
            Map<String, Object> body = Map.of(
                    "model", settings.modelName(),
                    "messages", List.of(
                            Map.of("role", "system", "content", systemPrompt),
                            Map.of("role", "user", "content", userPrompt)),
                    "temperature", 0.2);
            JsonNode answer = http.post()
                    .uri(settings.chatCompletionsUrl())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
            return contentOf(answer);
        } catch (RestClientException failure) {
            throw modelFailure(failure);
        } finally {
            modelAccess.release();
        }
    }

    /**
     * Der Fehler des Modellaufrufs — als {@link ModelUnavailableException}.
     *
     * <p>Die Meldung unterscheidet die Fälle: eine Zeitüberschreitung und ein
     * Ausfall sind verschiedene Ursachen — der Nutzer soll sie unterscheiden
     * können.
     */
    ModelUnavailableException modelFailure(RestClientException failure) {
        if (isTimeout(failure)) {
            log.warn("Das Modell hat nicht rechtzeitig geantwortet: {}", reason(failure));
            return new ModelUnavailableException(
                    "Das Modell hat nicht rechtzeitig geantwortet.", failure);
        }
        log.warn("Das Modell ist nicht erreichbar: {}", reason(failure));
        return new ModelUnavailableException("Das Modell ist nicht erreichbar.", failure);
    }

    /**
     * Der Modelldurchlass — ein Aufruf zur Zeit.
     *
     * <p>Der Server verarbeitet nur einen Request gleichzeitig. Ein zweiter
     * Aufruf wartet deshalb, statt ihn zu überlasten: die Warteschlange des
     * Servers wäre ein Fehler, den der Nutzer nicht verstehen kann.
     *
     * <p>Die Wartezeit ist so lang wie die Zeitgrenze des Aufrufs. Reicht sie
     * nicht, ist das Modell **ausgelastet** — ein eigener Fall mit eigener
     * Meldung, weil ein späterer Versuch Erfolg haben kann.
     */
    private void acquireModelAccess() {
        long waitMillis = Math.max(1L, settings.timeout().toMillis());
        try {
            if (!modelAccess.tryAcquire(waitMillis, TimeUnit.MILLISECONDS)) {
                log.warn("Das Modell ist ausgelastet — der Aufruf wurde nicht ausgeführt.");
                throw new ModelUnavailableException(
                        "Das Modell ist gerade ausgelastet — bitte später erneut versuchen.");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ModelUnavailableException("Der Modellaufruf wurde unterbrochen.", interrupted);
        }
    }

    /**
     * War die Zeitgrenze überschritten?
     *
     * <p>Der Client meldet eine Zeitüberschreitung als IOException in der
     * Ursache des Verbindungsfehlers — je nach Art als Socket-Timeout oder
     * als HTTP-Timeout.
     */
    boolean isTimeout(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof java.net.SocketTimeoutException
                    || cause instanceof java.net.http.HttpTimeoutException) {
                return true;
            }
            String message = cause.getMessage();
            if (message != null && message.toLowerCase(Locale.ROOT).contains("timed out")) {
                return true;
            }
            if (cause.getCause() == cause) {
                break;
            }
        }
        return false;
    }

    /**
     * Die Ursache des Fehlers — für das Protokoll.
     *
     * <p>Die Meldung der Wurzel nennt den Grund (Zeitüberschreitung,
     * Verbindung abgelehnt). Sie enthält **nicht** die Modellantwort.
     */
    private String reason(Throwable failure) {
        Throwable cause = failure;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        return cause.getClass().getSimpleName() + (message == null ? "" : ": " + message);
    }

    /**
     * Der Inhalt der Antwort — als JSON-Baum.
     *
     * <p>Der Text des Modells wird als JSON erwartet; trägt er keines, gibt es
     * keine verwertbaren Angaben (503).
     */
    private JsonNode contentOf(JsonNode answer) {
        if (answer == null || answer.isMissingNode()) {
            throw new ModelUnavailableException("Das Modell hat keine Antwort geliefert.");
        }
        JsonNode content = answer.path("choices").path(0).path("message").path("content");
        String text = content.isTextual() ? content.asString() : answer.toString();
        try {
            return mapper.readTree(text);
        } catch (RuntimeException failure) {
            throw new ModelUnavailableException(
                    "Das Modell hat keine verwertbaren Angaben geliefert.", failure);
        }
    }

    /**
     * Der Auftrag für die Planerzeugung: die Hausregeln, die Kandidaten aus
     * dem Bestand, der Gerichtsverlauf und — beim Nachbessern — die bereits
     * erkannten Verstöße.
     */
    private String planBrief(PlanRequest request) {
        StringBuilder brief = new StringBuilder();
        brief.append("Haushalt: ").append(request.householdName()).append("\n");
        brief.append("Hausregeln:\n");
        for (HouseholdRule rule : request.rules()) {
            brief.append("- ").append(rule.ruleType()).append(": ")
                    .append(rule.numericValue() != null ? rule.numericValue() : "")
                    .append(rule.textValue() != null ? " " + rule.textValue() : "")
                    .append(rule.exclusions().isEmpty() ? "" : " ausgeschlossen: " + rule.exclusions())
                    .append("\n");
        }
        brief.append("Kandidaten aus dem Bestand:\n");
        for (CandidateRecipe candidate : request.candidates()) {
            brief.append("- ").append(candidate.id()).append(": ").append(candidate.title())
                    .append(" (").append(String.join(", ", candidate.ingredients())).append(")\n");
        }
        if (!request.recentMeals().isEmpty()) {
            brief.append("Gerichte der letzten Wochen: ")
                    .append(String.join(", ", request.recentMeals())).append("\n");
        }
        if (!request.previousViolations().isEmpty()) {
            brief.append("Erkannte Verstöße — bitte bessere nach: ")
                    .append(String.join("; ", request.previousViolations())).append("\n");
        }
        return brief.toString();
    }

    // --- Auswertung der Antwort ---------------------------------------------------------

    private List<ProposedIngredient> ingredients(JsonNode node) {
        List<ProposedIngredient> ingredients = new ArrayList<>();
        if (!node.isArray()) {
            return List.copyOf(ingredients);
        }
        for (JsonNode item : node) {
            ingredients.add(new ProposedIngredient(
                    text(item, "name"),
                    decimal(item, "amount"),
                    text(item, "unit"),
                    text(item, "note"),
                    decimal(item, "price"),
                    category(text(item, "category"))));
        }
        return List.copyOf(ingredients);
    }

    private List<String> strings(JsonNode node) {
        List<String> values = new ArrayList<>();
        if (node.isArray()) {
            for (JsonNode item : node) {
                if (item.isTextual() && !item.asString().isBlank()) {
                    values.add(item.asString());
                }
            }
        }
        return List.copyOf(values);
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isTextual() && !value.asString().isBlank() ? value.asString() : null;
    }

    private Integer integer(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isNumber() ? value.asInt() : null;
    }

    private BigDecimal decimal(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isNumber() ? value.decimalValue() : null;
    }

    /**
     * Die Abteilung des Modells — eine unbekannte Abteilung wird zu
     * {@code null}. Das Modell darf keine Abteilung erfinden; die Anwendung
     * entscheidet, was mit einer fehlenden Abteilung geschieht.
     */
    private RecipeCategory category(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return RecipeCategory.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
