package de.householdmanager.adapters.inbound.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.householdmanager.application.port.in.CurrentUserPort;
import de.householdmanager.application.port.in.HouseholdRuleUseCase;
import de.householdmanager.application.port.in.HouseholdRuleUseCase.RuleCommand;
import de.householdmanager.application.port.in.HouseholdRuleUseCase.RuleView;
import de.householdmanager.domain.model.UserAccount;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Test des eingehenden Adapters: HTTP-Übersetzung des Hausregeln-Ports.
 */
@WebMvcTest(HouseholdRuleController.class)
@AutoConfigureMockMvc(addFilters = false) // Security wird separat getestet
class HouseholdRuleControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HouseholdRuleUseCase householdRuleUseCase;

    @MockitoBean
    private CurrentUserPort currentUserPort;

    @Test
    void listRules_returnsTheRulesOfTheHousehold() throws Exception {
        givenSignedInAs("alice");
        when(householdRuleUseCase.listRules("alice", 1L)).thenReturn(List.of(
                new RuleView("EXCLUDE_INGREDIENT", null, null, List.of()),
                new RuleView("MAX_MEAT_DAYS", new BigDecimal("2"), null, List.of()),
                new RuleView("MAX_ACTIVE_MINUTES", new BigDecimal("45"), null, List.of()),
                new RuleView("MAX_BUDGET", null, null, List.of()),
                new RuleView("REPEAT_DISTANCE", null, null, List.of()),
                new RuleView("MIN_FISH_DAYS", null, null, List.of()),
                new RuleView("MIN_VEGETARIAN_DAYS", null, null, List.of())));

        mockMvc.perform(get("/api/households/1/household-rules"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(7))
                .andExpect(jsonPath("$[1].ruleType").value("MAX_MEAT_DAYS"))
                .andExpect(jsonPath("$[1].numericValue").value(2))
                .andExpect(jsonPath("$[3].ruleType").value("MAX_BUDGET"))
                .andExpect(jsonPath("$[3].numericValue").doesNotExist());
    }

    @Test
    void updateRules_changesTheRules() throws Exception {
        givenSignedInAs("alice");
        when(householdRuleUseCase.updateRules(anyString(), anyLong(), any())).thenReturn(List.of(
                new RuleView("EXCLUDE_INGREDIENT", null, null, List.of("Pilze", "Oliven")),
                new RuleView("MAX_MEAT_DAYS", new BigDecimal("2"), null, List.of()),
                new RuleView("MAX_ACTIVE_MINUTES", null, null, List.of()),
                new RuleView("MAX_BUDGET", null, null, List.of()),
                new RuleView("REPEAT_DISTANCE", null, null, List.of()),
                new RuleView("MIN_FISH_DAYS", null, null, List.of()),
                new RuleView("MIN_VEGETARIAN_DAYS", null, null, List.of())));

        mockMvc.perform(put("/api/households/1/household-rules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                [{"ruleType":"EXCLUDE_INGREDIENT","exclusions":["Pilze","Oliven"]},
                                 {"ruleType":"MAX_MEAT_DAYS","numericValue":2}]"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ruleType").value("EXCLUDE_INGREDIENT"))
                .andExpect(jsonPath("$[0].exclusions[0]").value("Pilze"))
                .andExpect(jsonPath("$[1].numericValue").value(2));

        ArgumentCaptor<List<RuleCommand>> captor = ArgumentCaptor.forClass(List.class);
        verify(householdRuleUseCase).updateRules(org.mockito.ArgumentMatchers.eq("alice"),
                org.mockito.ArgumentMatchers.eq(1L), captor.capture());
        assertThat(captor.getValue()).hasSize(2);
    }

    @Test
    void listRules_withoutSignedInPerson_isUnauthorized() throws Exception {
        when(currentUserPort.currentUser()).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/households/1/household-rules"))
                .andExpect(status().isUnauthorized());
    }

    private void givenSignedInAs(String userId) {
        when(currentUserPort.currentUser())
                .thenReturn(Optional.of(new UserAccount(userId, userId, null)));
    }
}
