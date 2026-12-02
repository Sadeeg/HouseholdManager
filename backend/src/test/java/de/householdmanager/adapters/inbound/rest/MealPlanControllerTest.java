package de.householdmanager.adapters.inbound.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.householdmanager.application.port.in.CurrentUserPort;
import de.householdmanager.application.port.in.MealPlanUseCase;
import de.householdmanager.application.port.in.MealPlanUseCase.DraftEntryView;
import de.householdmanager.application.port.in.MealPlanUseCase.DraftView;
import de.householdmanager.application.port.in.MealPlanUseCase.DraftViolationView;
import de.householdmanager.application.port.in.MealPlanUseCase.PlanEntryView;
import de.householdmanager.application.port.in.MealPlanUseCase.PlanView;
import de.householdmanager.domain.model.DraftNotReleasableException;
import de.householdmanager.domain.model.InvalidRecipeException;
import de.householdmanager.domain.model.ModelUnavailableException;
import de.householdmanager.domain.model.RuleType;
import de.householdmanager.domain.model.UserAccount;
import java.math.BigDecimal;
import java.time.LocalDate;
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
 * Test des eingehenden Adapters: HTTP-Übersetzung des Plan-Ports.
 * Fachlogik ist gemockt — geprüft werden Pfade, Statuscodes und DTOs.
 */
@WebMvcTest(MealPlanController.class)
@AutoConfigureMockMvc(addFilters = false) // Security wird separat getestet
class MealPlanControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MealPlanUseCase mealPlanUseCase;

    @MockitoBean
    private CurrentUserPort currentUserPort;

    @Test
    void createDraft_createsADraft() throws Exception {
        givenSignedInAs("alice");
        when(mealPlanUseCase.createDraft("alice", 1L)).thenReturn(draft(7L, DraftStatusOpen()));

        mockMvc.perform(post("/api/households/1/meal-plans/drafts"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.entries[0].title").value("Kartoffelauflauf"))
                .andExpect(jsonPath("$.entries[0].servings").value(2))
                .andExpect(jsonPath("$.planValue").value(28.00));
    }

    @Test
    void updateDraftEntry_changesTheServings() throws Exception {
        givenSignedInAs("alice");
        when(mealPlanUseCase.updateDraftServings("alice", 1L, 7L, 70L, 4)).thenReturn(draft(7L, DraftStatusOpen()));

        mockMvc.perform(patch("/api/households/1/meal-plans/drafts/7/entries/70")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"servings\":4}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7));

        verify(mealPlanUseCase).updateDraftServings("alice", 1L, 7L, 70L, 4);
    }

    @Test
    void importDraftRecipe_importsTheMissingRecipe() throws Exception {
        givenSignedInAs("alice");
        when(mealPlanUseCase.importDraftRecipe("alice", 1L, 7L, 70L)).thenReturn(draft(7L, DraftStatusOpen()));

        mockMvc.perform(post("/api/households/1/meal-plans/drafts/7/entries/70/recipe"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7));

        verify(mealPlanUseCase).importDraftRecipe("alice", 1L, 7L, 70L);
    }

    @Test
    void importDraftRecipe_withoutSourceAndTitle_isBadRequest() throws Exception {
        givenSignedInAs("alice");
        doThrow(new InvalidRecipeException(
                "Zu diesem Gericht liegt weder eine erreichbare Quelle noch ein Titel vor."))
                .when(mealPlanUseCase).importDraftRecipe("alice", 1L, 7L, 70L);

        mockMvc.perform(post("/api/households/1/meal-plans/drafts/7/entries/70/recipe"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString(
                        "weder eine erreichbare Quelle noch ein Titel")));
    }

    @Test
    void importDraftRecipe_whenTheModelFails_isServiceUnavailable() throws Exception {
        givenSignedInAs("alice");
        doThrow(new ModelUnavailableException("Das Modell ist nicht erreichbar."))
                .when(mealPlanUseCase).importDraftRecipe("alice", 1L, 7L, 70L);

        mockMvc.perform(post("/api/households/1/meal-plans/drafts/7/entries/70/recipe"))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void releaseDraft_releasesTheDraft() throws Exception {
        givenSignedInAs("alice");

        mockMvc.perform(post("/api/households/1/meal-plans/drafts/7/release"))
                .andExpect(status().isNoContent());

        verify(mealPlanUseCase).releaseDraft("alice", 1L, 7L);
    }

    @Test
    void releaseDraft_whenNotReleasable_isConflict() throws Exception {
        givenSignedInAs("alice");
        doThrow(new DraftNotReleasableException("Für 1 Gericht(e) fehlt noch das Rezept."))
                .when(mealPlanUseCase).releaseDraft("alice", 1L, 7L);

        mockMvc.perform(post("/api/households/1/meal-plans/drafts/7/release"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Entwurf nicht freigebbar"));
    }

    @Test
    void discardDraft_discardsTheDraft() throws Exception {
        givenSignedInAs("alice");

        mockMvc.perform(post("/api/households/1/meal-plans/drafts/7/discard"))
                .andExpect(status().isNoContent());

        verify(mealPlanUseCase).discardDraft("alice", 1L, 7L);
    }

    @Test
    void skipEvening_marksTheEveningAsSkipped() throws Exception {
        givenSignedInAs("alice");
        when(mealPlanUseCase.skipEvening("alice", 1L, 70L)).thenReturn(plan());

        mockMvc.perform(post("/api/households/1/meal-plans/active/entries/70/skip"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries[6].skipped").value(true));

        verify(mealPlanUseCase).skipEvening("alice", 1L, 70L);
    }

    @Test
    void listDrafts_mapsTheDrafts() throws Exception {
        givenSignedInAs("alice");
        when(mealPlanUseCase.listDrafts("alice", 1L)).thenReturn(List.of(draft(7L, DraftStatusOpen())));

        mockMvc.perform(get("/api/households/1/meal-plans/drafts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(7))
                .andExpect(jsonPath("$[0].violations[0].ruleType").value("MAX_MEAT_DAYS"));
    }

    /** Der aktive Plan mit sieben Abenden — der letzte ist ausgefallen. */
    private PlanView plan() {
        List<PlanEntryView> entries = new java.util.ArrayList<>();
        for (int position = 0; position < 7; position++) {
            boolean skipped = position == 6;
            entries.add(new PlanEntryView(70L + position, LocalDate.of(2026, 1, 2).plusDays(position),
                    skipped ? null : 1L, skipped ? null : "Kartoffelauflauf", skipped ? 0 : 2, 30, skipped));
        }
        return new PlanView(5L, LocalDate.of(2026, 1, 2), LocalDate.of(2026, 1, 8),
                new BigDecimal("28.00"), LocalDate.of(2026, 1, 5), entries);
    }

    private DraftView draft(long id, String status) {        return new DraftView(id, status, LocalDate.of(2026, 1, 2), LocalDate.of(2026, 1, 8),
                new BigDecimal("28.00"), new BigDecimal("28.00"), 1, 2, 4,
                List.of(new DraftEntryView(70L, LocalDate.of(2026, 1, 2), 1L, "Kartoffelauflauf",
                        "https://example.org/auflauf", 2, false, 30)),
                List.of(new DraftViolationView(80L, RuleType.MAX_MEAT_DAYS,
                        "Der Plan enthält 1 Fleischabend(e), erlaubt sind 0.")));
    }

    private String DraftStatusOpen() {
        return "OPEN";
    }

    private void givenSignedInAs(String userId) {
        when(currentUserPort.currentUser())
                .thenReturn(Optional.of(new UserAccount(userId, userId, null)));
    }
}
