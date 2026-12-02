package de.householdmanager.adapters.outbound.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import de.householdmanager.application.port.out.PlanningModel.PlanProposal;
import de.householdmanager.application.port.out.PlanningModel.PlanRequest;
import de.householdmanager.application.port.out.PlanningModel.RecipeExtractionRequest;
import de.householdmanager.application.port.out.PlanningModel.RecipeProposal;
import de.householdmanager.config.ModelConfig;
import de.householdmanager.domain.model.ModelUnavailableException;
import de.householdmanager.domain.model.RecipeCategory;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/**
 * Test des ausgehenden Modell-Adapters gegen eine vorgespielte Antwort — ohne
 * Netz und ohne Schlüssel in der Umgebung.
 *
 * <p>Belegt AC2 (der Vorschlag nennt alle Angaben), das Verhalten ohne
 * Modellzugang (503) und die Regel, dass die Modellantwort nie in der
 * Fehlermeldung steht.
 */
class OpenAiPlanningModelAdapterTest {

    private static final String BASE_URL = "https://modell.example/v1";
    private static final String CHAT_URL = BASE_URL + "/chat/completions";
    private static final String SECRET = "super-geheim";

    private MockRestServiceServer server;
    private RestClient.Builder builder;
    private ModelConfig.ModelSettings settings;

    @BeforeEach
    void setUp() {
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        settings = new ModelConfig.ModelSettings(BASE_URL, SECRET, "ein-modell", Duration.ofSeconds(5));
    }

    // --- AC2: der Vorschlag nennt alle Angaben -------------------------------------

    @Test
    void proposeRecipe_readsTheAnglesFromTheModelAnswer() {
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("title", "Carbonara");
        content.put("baseServings", 4);
        content.put("activeMinutes", 20);
        content.put("totalMinutes", 45);
        content.put("sourceHint", "Mit Guanciale");
        content.put("hints", List.of("Scharf anbraten"));
        content.put("ingredients", List.of(Map.of(
                "name", "Spaghetti", "amount", 500, "unit", "g",
                "price", 2.5, "category", "GROCERIES")));
        givenTheModelAnswers(content);

        RecipeProposal proposal = adapter().proposeRecipe(
                new RecipeExtractionRequest("https://chef.example/pasta", "Der Quelltext"));

        assertThat(proposal.title()).isEqualTo("Carbonara");
        assertThat(proposal.baseServings()).isEqualTo(4);
        assertThat(proposal.activeMinutes()).isEqualTo(20);
        assertThat(proposal.totalMinutes()).isEqualTo(45);
        assertThat(proposal.sourceHint()).isEqualTo("Mit Guanciale");
        assertThat(proposal.hints()).containsExactly("Scharf anbraten");
        assertThat(proposal.ingredients()).hasSize(1);
        assertThat(proposal.ingredients().get(0).name()).isEqualTo("Spaghetti");
        assertThat(proposal.ingredients().get(0).amount()).isEqualByComparingTo("500");
        assertThat(proposal.ingredients().get(0).unit()).isEqualTo("g");
        assertThat(proposal.ingredients().get(0).price()).isEqualByComparingTo("2.5");
        assertThat(proposal.ingredients().get(0).category()).isEqualTo(RecipeCategory.GROCERIES);
    }

    @Test
    void proposeRecipe_sendsTheSourceTextToTheModel() {
        server.expect(requestTo(CHAT_URL))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "Der Quelltext der Seite")))
                .andRespond(withSuccess(modelAnswers(Map.of()), MediaType.APPLICATION_JSON));

        adapter().proposeRecipe(new RecipeExtractionRequest("https://chef.example/pasta",
                "Der Quelltext der Seite"));

        server.verify();
    }

    @Test
    void proposeRecipe_readsAnAnswerThatIsAlreadyJson() {
        server.expect(requestTo(CHAT_URL)).andRespond(withSuccess("""
                {"title":"Carbonara","baseServings":4,"ingredients":[]}
                """, MediaType.APPLICATION_JSON));

        RecipeProposal proposal = adapter().proposeRecipe(
                new RecipeExtractionRequest("https://chef.example/pasta", "Text"));

        assertThat(proposal.title()).isEqualTo("Carbonara");
    }

    @Test
    void proposeRecipe_withAnUnknownCategory_leavesTheCategoryOpen() {
        givenTheModelAnswers(Map.of(
                "title", "Ragout",
                "ingredients", List.of(Map.of("name", "Rindfleisch", "category", "FLEISCH"))));

        RecipeProposal proposal = adapter().proposeRecipe(
                new RecipeExtractionRequest("https://chef.example/pasta", "Text"));

        assertThat(proposal.ingredients().get(0).category()).isNull();
    }

    // --- Ohne Modellzugang (503) -------------------------------------------------------

    @Test
    void proposeRecipe_withoutAnApiKey_reportsNoModelAccess() {
        settings = new ModelConfig.ModelSettings(BASE_URL, "", "ein-modell", Duration.ofSeconds(5));

        assertThatThrownBy(() -> adapter().proposeRecipe(
                new RecipeExtractionRequest("https://chef.example/pasta", "Text")))
                .isInstanceOf(ModelUnavailableException.class)
                .hasMessageNotContaining("chef.example");
        server.verify();
    }

    @Test
    void proposeRecipe_withoutABaseUrl_reportsNoModelAccess() {
        settings = new ModelConfig.ModelSettings("", SECRET, "ein-modell", Duration.ofSeconds(5));

        assertThatThrownBy(() -> adapter().proposeRecipe(
                new RecipeExtractionRequest("https://chef.example/pasta", "Text")))
                .isInstanceOf(ModelUnavailableException.class);
        server.verify();
    }

    @Test
    void proposeRecipe_whenTheModelFails_reportsNoModelAccessWithoutTheAnswer() {
        server.expect(requestTo(CHAT_URL)).andRespond(withServerError());

        assertThatThrownBy(() -> adapter().proposeRecipe(
                new RecipeExtractionRequest("https://chef.example/pasta", "Text")))
                .isInstanceOf(ModelUnavailableException.class)
                .hasMessageNotContaining(CHAT_URL)
                .hasMessageNotContaining(SECRET);
    }

    @Test
    void proposeRecipe_whenTheAnswerIsNoJson_reportsNoUsableAnswer() {
        server.expect(requestTo(CHAT_URL)).andRespond(withSuccess(
                "{\"choices\":[{\"message\":{\"content\":\"kein JSON\"}}]}",
                MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> adapter().proposeRecipe(
                new RecipeExtractionRequest("https://chef.example/pasta", "Text")))
                .isInstanceOf(ModelUnavailableException.class)
                .hasMessageNotContaining("kein JSON");
    }

    // --- Issue #45: das Rezept erfinden ---------------------------------------------------

    @Test
    void composeRecipe_readsTheIngredientsFromTheModelAnswer() {
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("title", "Kartoffelauflauf");
        content.put("baseServings", 4);
        content.put("activeMinutes", 30);
        content.put("totalMinutes", 75);
        content.put("ingredients", List.of(
                Map.of("name", "Kartoffeln", "amount", 1.5, "unit", "kg",
                        "price", 2.49, "category", "PRODUCE"),
                Map.of("name", "Eier", "amount", 2, "unit", "St",
                        "price", 1.0, "category", "DAIRY_EGGS")));
        givenTheModelAnswers(content);

        RecipeProposal proposal = adapter().composeRecipe("Kartoffelauflauf");

        assertThat(proposal.title()).isEqualTo("Kartoffelauflauf");
        assertThat(proposal.baseServings()).isEqualTo(4);
        assertThat(proposal.activeMinutes()).isEqualTo(30);
        assertThat(proposal.totalMinutes()).isEqualTo(75);
        assertThat(proposal.ingredients()).hasSize(2);
        assertThat(proposal.ingredients().get(0).name()).isEqualTo("Kartoffeln");
        assertThat(proposal.ingredients().get(0).amount()).isEqualByComparingTo("1.5");
        assertThat(proposal.ingredients().get(0).unit()).isEqualTo("kg");
        assertThat(proposal.ingredients().get(0).price()).isEqualByComparingTo("2.49");
        assertThat(proposal.ingredients().get(0).category()).isEqualTo(RecipeCategory.PRODUCE);
        assertThat(proposal.ingredients().get(1).category()).isEqualTo(RecipeCategory.DAIRY_EGGS);
    }

    @Test
    void composeRecipe_sendsTheDishTitleToTheModel() {
        server.expect(requestTo(CHAT_URL))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Kartoffelauflauf")))
                .andRespond(withSuccess(modelAnswers(Map.of()), MediaType.APPLICATION_JSON));

        adapter().composeRecipe("Kartoffelauflauf");

        server.verify();
    }

    @Test
    void composeRecipe_withoutAnApiKey_reportsNoModelAccess() {
        settings = new ModelConfig.ModelSettings(BASE_URL, "", "ein-modell", Duration.ofSeconds(5));

        assertThatThrownBy(() -> adapter().composeRecipe("Kartoffelauflauf"))
                .isInstanceOf(ModelUnavailableException.class)
                .hasMessageNotContaining("Kartoffelauflauf");
        server.verify();
    }

    @Test
    void composeRecipe_whenTheModelFails_reportsNoModelAccessWithoutTheAnswer() {
        server.expect(requestTo(CHAT_URL)).andRespond(withServerError());

        assertThatThrownBy(() -> adapter().composeRecipe("Kartoffelauflauf"))
                .isInstanceOf(ModelUnavailableException.class)
                .hasMessageNotContaining(CHAT_URL)
                .hasMessageNotContaining(SECRET);
    }

    // --- Planerzeugung (Phase 2) --------------------------------------------------------

    @Test
    void proposePlan_readsTheMealsFromTheModelAnswer() {
        givenTheModelAnswers(Map.of("meals", List.of(
                Map.of("title", "Carbonara", "recipeId", 7, "servings", 4),
                Map.of("title", "Bolognese", "sourceUrl", "https://chef.example/bolognese"))));

        PlanProposal proposal = adapter().proposePlan(new PlanRequest("Zuhause",
                List.of(), List.of(), List.of(), List.of()));

        assertThat(proposal.meals()).hasSize(2);
        assertThat(proposal.meals().get(0).title()).isEqualTo("Carbonara");
        assertThat(proposal.meals().get(0).recipeId()).isEqualTo(7L);
        assertThat(proposal.meals().get(0).servings()).isEqualTo(4);
        assertThat(proposal.meals().get(1).recipeId()).isNull();
        assertThat(proposal.meals().get(1).sourceUrl()).isEqualTo("https://chef.example/bolognese");
    }

    @Test
    void proposePlan_sendsTheRulesAndTheCandidatesToTheModel() {
        server.expect(requestTo(CHAT_URL))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Zuhause")))
                .andRespond(withSuccess(modelAnswers(Map.of("meals", List.of())),
                        MediaType.APPLICATION_JSON));

        adapter().proposePlan(new PlanRequest("Zuhause", List.of(), List.of(), List.of(), List.of()));

        server.verify();
    }

    // --- Hilfen --------------------------------------------------------------------------

    private OpenAiPlanningModelAdapter adapter() {
        return new OpenAiPlanningModelAdapter(builder.build(), settings,
                JsonMapper.builder().build());
    }

    /**
     * Das Modell antwortet mit dem üblichen OpenAI-Gebilde; der Inhalt der
     * Nachricht ist das JSON, das der Adapter erwartet.
     */
    private void givenTheModelAnswers(Map<String, Object> content) {
        server.expect(requestTo(CHAT_URL)).andRespond(
                withSuccess(modelAnswers(content), MediaType.APPLICATION_JSON));
    }

    /**
     * Das OpenAI-Gebilde um einen JSON-Inhalt.
     *
     * <p>Der Inhalt der Nachricht ist bei einem OpenAI-kompatiblen Endpunkt
     * ein <em>Text</em>, der JSON trägt — so erwartet es der Adapter.
     */
    private String modelAnswers(Map<String, Object> content) {
        JsonMapper mapper = JsonMapper.builder().build();
        return mapper.writeValueAsString(Map.of(
                "choices", List.of(Map.of("message",
                        Map.of("content", mapper.writeValueAsString(content))))));
    }
}
