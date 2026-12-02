package de.householdmanager.adapters.outbound.recipe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import de.householdmanager.application.port.out.RecipeSourceFeed.SourcePage;
import de.householdmanager.domain.model.RecipeImportFailedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * Test des ausgehenden Quellen-Adapters gegen eine vorgespielte Antwort —
 * ohne Netz.
 *
 * <p>Belegt AC7 (eine nicht lesbare Quelle meldet den Fehler, ohne Adresse
 * und Text in der Meldung) und die Bereinigung des Seitentexts.
 */
class HttpRecipeSourceFeedAdapterTest {

    private static final String URL = "https://chef.example/pasta";

    private MockRestServiceServer server;
    private RestClient.Builder builder;

    @BeforeEach
    void setUp() {
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
    }

    @Test
    void fetch_readsTheTitleAndTheTextOfThePage() {
        given("""
                <html><head><title>Carbonara</title></head>
                <body><h1>Carbonara</h1><p>500 g Spaghetti</p></body></html>
                """);

        SourcePage page = adapter().fetch(URL);

        assertThat(page.url()).isEqualTo(URL);
        assertThat(page.title()).isEqualTo("Carbonara");
        assertThat(page.text()).contains("500 g Spaghetti");
    }

    @Test
    void fetch_stripsScriptsStylesAndTags() {
        given("""
                <html><head><title>Carbonara</title>
                <style>.x { color: red; }</style></head>
                <body><script>alert('nicht der Rezepttext');</script>
                <p>500 g Spaghetti</p></body></html>
                """);

        SourcePage page = adapter().fetch(URL);

        assertThat(page.text()).contains("500 g Spaghetti");
        assertThat(page.text()).doesNotContain("alert");
        assertThat(page.text()).doesNotContain("color: red");
        assertThat(page.text()).doesNotContain("<p>");
    }

    @Test
    void fetch_withoutATitle_deliversAnEmptyTitle() {
        given("<html><body><p>500 g Spaghetti</p></body></html>");

        SourcePage page = adapter().fetch(URL);

        assertThat(page.title()).isEmpty();
        assertThat(page.text()).contains("500 g Spaghetti");
    }

    @Test
    void fetch_whenTheSourceFails_reportsTheFailureWithoutTheAddress() {
        server.expect(requestTo(URL)).andRespond(withServerError());

        assertThatThrownBy(() -> adapter().fetch(URL))
                .isInstanceOf(RecipeImportFailedException.class)
                .hasMessageNotContaining(URL);
    }

    @Test
    void fetch_whenThePageIsEmpty_reportsTheFailure() {
        given("   ");

        assertThatThrownBy(() -> adapter().fetch(URL))
                .isInstanceOf(RecipeImportFailedException.class);
    }

    /**
     * Der Abruf **identifiziert sich**. Ohne User-Agent sendet die JVM
     * „Java/25" — große Quellen (etwa Wikimedia) lehnen solche Requests mit
     * 403 ab, obwohl die Seite erreichbar ist. Der Adapter tarnt sich
     * nicht als Browser, sondern nennt sich HouseholdManager.
     */
    @Test
    void fetch_identifiesItselfWithAUserAgent() {
        server.expect(requestTo(URL))
                .andExpect(header("User-Agent", "HouseholdManager/1.0 (+Rezeptimport; https://github.com/Sadeeg/HouseholdManager)"))
                .andRespond(withSuccess("<html><body><p>500 g Spaghetti</p></body></html>",
                        MediaType.TEXT_HTML));

        adapter().fetch(URL);

        server.verify();
    }

    private HttpRecipeSourceFeedAdapter adapter() {
        return new HttpRecipeSourceFeedAdapter(builder.build());
    }

    private void given(String html) {
        server.expect(requestTo(URL)).andRespond(withSuccess(html, MediaType.TEXT_HTML));
    }
}
