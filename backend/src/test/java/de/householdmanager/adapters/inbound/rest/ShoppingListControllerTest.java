package de.householdmanager.adapters.inbound.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.householdmanager.application.port.in.CurrentUserPort;
import de.householdmanager.application.port.in.ShoppingListUseCase;
import de.householdmanager.application.port.in.ShoppingListUseCase.CategorySumView;
import de.householdmanager.application.port.in.ShoppingListUseCase.ShoppingListItemView;
import de.householdmanager.application.port.in.ShoppingListUseCase.ShoppingListView;
import de.householdmanager.domain.model.InvalidShoppingListItemException;
import de.householdmanager.domain.model.RecipeCategory;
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
 * Test des eingehenden Adapters: HTTP-Übersetzung des Einkaufslisten-Ports.
 */
@WebMvcTest(ShoppingListController.class)
@AutoConfigureMockMvc(addFilters = false)
class ShoppingListControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ShoppingListUseCase shoppingListUseCase;

    @MockitoBean
    private CurrentUserPort currentUserPort;

    @Test
    void getShoppingList_mapsTheList() throws Exception {
        givenSignedInAs("alice");
        when(shoppingListUseCase.getShoppingList("alice", 1L)).thenReturn(list());

        mockMvc.perform(get("/api/households/1/shopping-list"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].name").value("Kartoffeln"))
                .andExpect(jsonPath("$.items[0].amount").value(1.5))
                .andExpect(jsonPath("$.categorySums[0].category").value("PRODUCE"))
                .andExpect(jsonPath("$.total").value(2.49));
    }

    @Test
    void addItem_createsAnOwnItem() throws Exception {
        givenSignedInAs("alice");
        when(shoppingListUseCase.addOwnItem(anyString(), anyLong(), any()))
                .thenReturn(new ShoppingListItemView(5L, "Geburtstagskerzen", new BigDecimal("1"), "St",
                        new BigDecimal("3.00"), RecipeCategory.GROCERIES, false, true, null, null));

        mockMvc.perform(post("/api/households/1/shopping-list/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Geburtstagskerzen\",\"amount\":1,\"unit\":\"St\","
                                + "\"price\":3.00,\"category\":\"GROCERIES\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.name").value("Geburtstagskerzen"))
                .andExpect(jsonPath("$.own").value(true));
    }

    @Test
    void addItem_withoutName_isBadRequest() throws Exception {
        givenSignedInAs("alice");

        mockMvc.perform(post("/api/households/1/shopping-list/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"  \",\"amount\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Ungültige Anfrage"));
    }

    @Test
    void addItem_withoutName_isRejectedByTheApplication() throws Exception {
        givenSignedInAs("alice");
        when(shoppingListUseCase.addOwnItem(anyString(), anyLong(), any()))
                .thenThrow(new InvalidShoppingListItemException(
                        "Ein eigener Einkaufsartikel braucht eine Bezeichnung."));

        mockMvc.perform(post("/api/households/1/shopping-list/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Kerzen\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Ungültiger Einkaufsartikel"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("Bezeichnung")));
    }

    @Test
    void deleteItem_deletesTheOwnItem() throws Exception {
        givenSignedInAs("alice");

        mockMvc.perform(delete("/api/households/1/shopping-list/items/5"))
                .andExpect(status().isNoContent());

        verify(shoppingListUseCase).deleteOwnItem("alice", 1L, 5L);
    }

    @Test
    void checkItem_checksTheOwnItem() throws Exception {
        givenSignedInAs("alice");

        mockMvc.perform(post("/api/households/1/shopping-list/items/5/check"))
                .andExpect(status().isNoContent());

        verify(shoppingListUseCase).checkOwnItem("alice", 1L, 5L);
    }

    @Test
    void checkIngredient_checksTheDerivedItem() throws Exception {
        givenSignedInAs("alice");

        mockMvc.perform(post("/api/households/1/shopping-list/entries/70/ingredients/11/check"))
                .andExpect(status().isNoContent());

        verify(shoppingListUseCase).checkEntryIngredient("alice", 1L, 70L, 11L);
    }

    private ShoppingListView list() {
        return new ShoppingListView(
                List.of(new ShoppingListItemView(null, "Kartoffeln", new BigDecimal("1.5"), "kg",
                        new BigDecimal("2.49"), RecipeCategory.PRODUCE, false, false, 70L, 11L)),
                List.of(new CategorySumView(RecipeCategory.PRODUCE, new BigDecimal("2.49"))),
                new BigDecimal("2.49"), LocalDate.of(2026, 1, 5));
    }

    private void givenSignedInAs(String userId) {
        when(currentUserPort.currentUser())
                .thenReturn(Optional.of(new UserAccount(userId, userId, null)));
    }
}
