package de.householdmanager.adapters.inbound.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.householdmanager.application.port.in.CurrentUserPort;
import de.householdmanager.application.port.in.RecipeUseCase;
import de.householdmanager.application.port.in.RecipeUseCase.ImportProposalView;
import de.householdmanager.application.port.in.RecipeUseCase.IngredientProposalView;
import de.householdmanager.application.port.in.RecipeUseCase.NoteView;
import de.householdmanager.application.port.in.RecipeUseCase.IngredientView;
import de.householdmanager.application.port.in.RecipeUseCase.RecipeSummaryView;
import de.householdmanager.application.port.in.RecipeUseCase.RecipeView;
import de.householdmanager.domain.model.DuplicateRecipeSourceException;
import de.householdmanager.domain.model.ModelUnavailableException;
import de.householdmanager.domain.model.RecipeCategory;
import de.householdmanager.domain.model.RecipeInUseException;
import de.householdmanager.domain.model.UserAccount;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Test des eingehenden Adapters: HTTP-Übersetzung des Rezept-Ports.
 * Fachlogik ist gemockt — geprüft werden Pfade, Statuscodes und DTOs.
 */
@WebMvcTest(RecipeController.class)
@AutoConfigureMockMvc(addFilters = false) // Security wird separat getestet
class RecipeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RecipeUseCase recipeUseCase;

    @MockitoBean
    private CurrentUserPort currentUserPort;

    @Test
    void proposeImport_acceptsASourceUrlAndReturnsTheProposal() throws Exception {
        givenSignedInAs("alice");
        when(recipeUseCase.proposeImport("alice", 1L, "https://example.org/gericht"))
                .thenReturn(new ImportProposalView("https://example.org/gericht", "Kartoffelauflauf",
                        4, 30, 75, "Aus dem eigenen Ofen",
                        List.of(new IngredientProposalView("Kartoffeln", new BigDecimal("1.5"), "kg",
                                null, new BigDecimal("2.49"), RecipeCategory.PRODUCE)),
                        List.of("Schneiden dauert etwas")));

        mockMvc.perform(post("/api/households/1/recipes/import")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceUrl\":\"https://example.org/gericht\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sourceUrl").value("https://example.org/gericht"))
                .andExpect(jsonPath("$.title").value("Kartoffelauflauf"))
                .andExpect(jsonPath("$.baseServings").value(4))
                .andExpect(jsonPath("$.activeMinutes").value(30))
                .andExpect(jsonPath("$.totalMinutes").value(75))
                .andExpect(jsonPath("$.ingredients[0].name").value("Kartoffeln"))
                .andExpect(jsonPath("$.ingredients[0].amount").value(1.5))
                .andExpect(jsonPath("$.ingredients[0].category").value("PRODUCE"))
                .andExpect(jsonPath("$.hints[0]").value("Schneiden dauert etwas"));
    }

    @Test
    void proposeImport_withoutSourceUrl_isBadRequest() throws Exception {
        givenSignedInAs("alice");

        mockMvc.perform(post("/api/households/1/recipes/import")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceUrl\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Ungültige Anfrage"));
    }

    @Test
    void listRecipes_mapsTheSummaries() throws Exception {
        givenSignedInAs("alice");
        when(recipeUseCase.listRecipes("alice", 1L, null, null))
                .thenReturn(List.of(new RecipeSummaryView(10L, "Kartoffelauflauf",
                        "https://example.org/gericht", 4, 30, 75,
                        List.of(RecipeCategory.PRODUCE), new BigDecimal("2.49"))));

        mockMvc.perform(get("/api/households/1/recipes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(10))
                .andExpect(jsonPath("$[0].title").value("Kartoffelauflauf"))
                .andExpect(jsonPath("$[0].sourceUrl").value("https://example.org/gericht"))
                .andExpect(jsonPath("$[0].baseServings").value(4))
                .andExpect(jsonPath("$[0].categories[0]").value("PRODUCE"));
    }

    @Test
    void getRecipe_mapsTheRecipeWithItsIngredients() throws Exception {
        givenSignedInAs("alice");
        when(recipeUseCase.getRecipe("alice", 1L, 10L))
                .thenReturn(new RecipeView(10L, "https://example.org/gericht", "Kartoffelauflauf",
                        4, 30, 75, "Aus dem eigenen Ofen",
                        List.of(new IngredientView(1L, "Kartoffeln", new BigDecimal("1.5"), "kg",
                                null, new BigDecimal("2.49"), RecipeCategory.PRODUCE, 0)),
                        List.of(), null));

        mockMvc.perform(get("/api/households/1/recipes/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.sourceUrl").value("https://example.org/gericht"))
                .andExpect(jsonPath("$.ingredients[0].name").value("Kartoffeln"))
                .andExpect(jsonPath("$.ingredients[0].price").value(2.49));
    }

    @Test
    void saveRecipe_mapsTheConfirmedRecipe() throws Exception {
        givenSignedInAs("alice");
        when(recipeUseCase.saveRecipe(anyString(), anyLong(), any()))
                .thenReturn(new RecipeView(11L, "https://example.org/gericht", "Kartoffelauflauf",
                        4, 30, 75, null, List.of(), List.of(), null));

        mockMvc.perform(post("/api/households/1/recipes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceUrl":"https://example.org/gericht","title":"Kartoffelauflauf",
                                 "baseServings":4,"activeMinutes":30,"totalMinutes":75,
                                 "ingredients":[{"name":"Kartoffeln","amount":1.5,"unit":"kg",
                                                 "category":"PRODUCE"}]}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(11))
                .andExpect(jsonPath("$.title").value("Kartoffelauflauf"));
    }

    @Test
    void saveRecipe_withoutTitle_isBadRequest() throws Exception {
        givenSignedInAs("alice");

        mockMvc.perform(post("/api/households/1/recipes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceUrl":"https://example.org/gericht","title":"  ",
                                 "baseServings":4,"activeMinutes":30,"totalMinutes":75}"""))
                .andExpect(status().isBadRequest());
    }

    // --- Löschen (AC51) ------------------------------------------------------------------

    @Test
    void deleteRecipe_deletesTheRecipe() throws Exception {
        givenSignedInAs("alice");

        mockMvc.perform(delete("/api/households/1/recipes/10"))
                .andExpect(status().isNoContent());

        verify(recipeUseCase).deleteRecipe("alice", 1L, 10L);
    }

    @Test
    void deleteRecipe_whenTheRecipeIsUsedInAPlan_isConflict() throws Exception {
        givenSignedInAs("alice");
        doThrow(new RecipeInUseException(
                "Das Rezept steht in einem aktiven Plan — es kann noch nicht gelöscht werden."))
                .when(recipeUseCase).deleteRecipe("alice", 1L, 10L);

        mockMvc.perform(delete("/api/households/1/recipes/10"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Rezept wird noch gebraucht"));
    }

    // --- Notizen ---------------------------------------------------------------------------

    @Test
    void listNotes_mapsTheNotes() throws Exception {
        givenSignedInAs("alice");
        when(recipeUseCase.listNotes("alice", 1L, 10L))
                .thenReturn(List.of(new NoteView(1L, "Mehr Parmesan",
                        Instant.parse("2026-02-01T08:00:00Z"))));

        mockMvc.perform(get("/api/households/1/recipes/10/notes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].text").value("Mehr Parmesan"));
    }

    @Test
    void addNote_createsTheNote() throws Exception {
        givenSignedInAs("alice");
        when(recipeUseCase.addNote("alice", 1L, 10L, "Mehr Parmesan"))
                .thenReturn(new NoteView(2L, "Mehr Parmesan",
                        Instant.parse("2026-02-01T08:00:00Z")));

        mockMvc.perform(post("/api/households/1/recipes/10/notes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Mehr Parmesan\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(2))
                .andExpect(jsonPath("$.text").value("Mehr Parmesan"));
    }

    @Test
    void addNote_withoutText_isBadRequest() throws Exception {
        givenSignedInAs("alice");

        mockMvc.perform(post("/api/households/1/recipes/10/notes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"  \"}"))
                .andExpect(status().isBadRequest());
    }

    // --- Fehlerbilder (AC7, AC8, 503) --------------------------------------------------------

    @Test
    void proposeImport_withAKnownSourceUrl_isConflict() throws Exception {
        givenSignedInAs("alice");
        when(recipeUseCase.proposeImport(anyString(), anyLong(), anyString()))
                .thenThrow(new DuplicateRecipeSourceException(
                        "Zu dieser Quelle gibt es im Haushalt bereits ein Rezept."));

        mockMvc.perform(post("/api/households/1/recipes/import")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceUrl\":\"https://example.org/gericht\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Quelle bereits gespeichert"));
    }

    @Test
    void proposeImport_withoutModelAccess_isServiceUnavailable() throws Exception {
        givenSignedInAs("alice");
        when(recipeUseCase.proposeImport(anyString(), anyLong(), anyString()))
                .thenThrow(new ModelUnavailableException("Es ist kein Modellzugang hinterlegt."));

        mockMvc.perform(post("/api/households/1/recipes/import")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceUrl\":\"https://example.org/gericht\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.title").value("Kein Modellzugang"));
    }

    private void givenSignedInAs(String userId) {
        when(currentUserPort.currentUser())
                .thenReturn(Optional.of(new UserAccount(userId, userId, null)));
    }
}
