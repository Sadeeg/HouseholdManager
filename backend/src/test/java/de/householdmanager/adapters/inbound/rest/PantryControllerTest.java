package de.householdmanager.adapters.inbound.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.householdmanager.application.port.in.CurrentUserPort;
import de.householdmanager.application.port.in.PantryUseCase;
import de.householdmanager.application.port.in.PantryUseCase.PantryStockView;
import de.householdmanager.domain.model.InvalidShoppingListItemException;
import de.householdmanager.domain.model.PantryStockExceededException;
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
 * Test des eingehenden Adapters: HTTP-Übersetzung des Vorrats-Ports.
 */
@WebMvcTest(PantryController.class)
@AutoConfigureMockMvc(addFilters = false)
class PantryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PantryUseCase pantryUseCase;

    @MockitoBean
    private CurrentUserPort currentUserPort;

    @Test
    void listStocks_mapsTheStock() throws Exception {
        givenSignedInAs("alice");
        when(pantryUseCase.listStocks("alice", 1L)).thenReturn(List.of(new PantryStockView(3L, "Kartoffeln",
                new BigDecimal("2.00"), "kg", Instant.parse("2026-01-01T10:15:30Z"))));

        mockMvc.perform(get("/api/households/1/pantry"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(3))
                .andExpect(jsonPath("$[0].name").value("Kartoffeln"))
                .andExpect(jsonPath("$[0].amount").value(2.00))
                .andExpect(jsonPath("$[0].unit").value("kg"));
    }

    @Test
    void consume_beyondTheStock_isBadRequestAndNamesTheArticle() throws Exception {
        givenSignedInAs("alice");
        doThrow(new PantryStockExceededException("Der Bestand von 'Kartoffeln' reicht nicht: "
                + "0.50 kg vorhanden, 2.00 abzubuchen."))
                .when(pantryUseCase).consume(anyString(), anyLong(), anyLong(), any());

        mockMvc.perform(post("/api/households/1/pantry/stocks/3/consumptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":2.00}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Bestand reicht nicht"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("Kartoffeln")));
    }

    @Test
    void consume_lowersTheStock() throws Exception {
        givenSignedInAs("alice");

        mockMvc.perform(post("/api/households/1/pantry/stocks/3/consumptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":0.50}"))
                .andExpect(status().isNoContent());
    }

    /**
     * Eine negative Sollmenge wird abgelehnt (K3) — der Bestand darf nicht
     * negativ werden.
     */
    @Test
    void correctStock_withANegativeAmount_isBadRequest() throws Exception {
        givenSignedInAs("alice");
        doThrow(new InvalidShoppingListItemException("Der Bestand darf nicht negativ werden."))
                .when(pantryUseCase).correctStock(anyString(), anyLong(), anyLong(), any());

        mockMvc.perform(put("/api/households/1/pantry/stocks/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":-1.00}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(
                        org.hamcrest.Matchers.containsString("negativ")));
    }

    private void givenSignedInAs(String userId) {
        when(currentUserPort.currentUser())
                .thenReturn(Optional.of(new UserAccount(userId, userId, null)));
    }
}
