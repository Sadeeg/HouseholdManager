package de.householdmanager.config;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Die Verdrahtung der Modellanbindung (Issue #38): Endpunkt, Schlüssel,
 * Modellname und Abrufzeit.
 *
 * <p>Das Modell wird über einen OpenAI-kompatiblen Endpunkt angesprochen
 * (Annahme 1 des Issues). Der Schlüssel kommt aus der Umgebung — nie aus dem
 * Repository. Ohne Schlüssel ist kein Modellzugang vorhanden: die betroffenen
 * Funktionen melden 503, statt still zu scheitern.
 *
 * <p>Der Client trägt <strong>keine</strong> Basis-URL: er spricht absolute
 * Adressen an — den Modell-Endpunkt und die Rezeptquelle. Damit braucht die
 * Anwendung nur einen weiteren HTTP-Client.
 *
 * <p>Alle Werte haben einen Default in {@code application.yml} — die
 * Anwendung startet also auch ohne {@code .env}. Die Defaults sind leer:
 * ohne Endpunkt und Schlüssel gibt es keinen Modellzugang (503).
 *
 * <p>Bewusst nicht in {@link ApplicationConfig}: der Adapter hängt an dieser
 * Bean, die Verdrahtung der Planung hängt am Scheduler-Adapter — über den
 * Use Case würde daraus ein Zyklus.
 */
@Configuration
public class ModelConfig {

    /**
     * Der Qualifizier des Planungs-Clients — zugleich sein Bean-Name.
     *
     * <p>Die Anwendung hat mehrere HTTP-Clients (ICS-Quelle, Telegram-Bot-API,
     * Planung). Ohne Qualifizier findet Spring für die Abhängigkeit keinen
     * eindeutigen Kandidaten und der Start der Anwendung bricht ab.
     */
    public static final String PLANNING_CLIENT = "planningRestClient";

    /**
     * Die Einstellungen des Modells.
     *
     * <p>Der Schlüssel ist ein eigener Typ: ein nackter {@code String}-Bean
     * würde mit jeder anderen String-Bean im Kontext kollidieren. Die
     * {@code toString} nennt den Schlüssel nie.
     */
    public record ModelSettings(String baseUrl, String apiKey, String modelName, Duration timeout) {

        /** Ist ein Schlüssel hinterlegt? */
        public boolean hasApiKey() {
            return apiKey != null && !apiKey.isBlank();
        }

        /** Ist ein Endpunkt hinterlegt? */
        public boolean hasBaseUrl() {
            return baseUrl != null && !baseUrl.isBlank();
        }

        /**
         * Ist das Modell nutzbar? Ohne Endpunkt oder ohne Schlüssel gibt es
         * keinen Modellzugang — die betroffenen Funktionen melden dann 503.
         */
        public boolean isConfigured() {
            return hasBaseUrl() && hasApiKey();
        }

        /** Die Adresse des Chat-Endpunkts (ohne abschließenden Slash). */
        public String chatCompletionsUrl() {
            String base = baseUrl == null ? "" : baseUrl.trim();
            while (base.endsWith("/")) {
                base = base.substring(0, base.length() - 1);
            }
            return base + "/chat/completions";
        }

        @Override
        public String toString() {
            return "ModelSettings[baseUrl=" + baseUrl + ", model=" + modelName
                    + ", apiKey=" + (hasApiKey() ? "gesetzt" : "nicht gesetzt") + "]";
        }
    }

    /** Die Einstellungen des Modells — aus der Umgebung, nie protokolliert. */
    @Bean
    public ModelSettings modelSettings(
            @Value("${householdmanager.model.base-url:}") String baseUrl,
            @Value("${householdmanager.model.api-key:}") String apiKey,
            @Value("${householdmanager.model.name:}") String modelName,
            @Value("${householdmanager.model.timeout:30s}") Duration timeout) {
        return new ModelSettings(baseUrl == null ? "" : baseUrl.trim(),
                apiKey == null ? "" : apiKey.trim(),
                modelName == null ? "" : modelName.trim(),
                timeout);
    }

    /**
     * Der HTTP-Client für Modell und Rezeptquelle. Die Zeitgrenze verhindert,
     * dass ein hängender Server den Aufruf blockiert.
     */
    @Bean
    @Qualifier(PLANNING_CLIENT)
    public RestClient planningRestClient(
            RestClient.Builder restClientBuilder,
            @Value("${householdmanager.model.timeout:30s}") Duration timeout) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout((int) timeout.toMillis());
        requestFactory.setReadTimeout((int) timeout.toMillis());
        return restClientBuilder.requestFactory(requestFactory).build();
    }
}
