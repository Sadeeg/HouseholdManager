package de.householdmanager.adapters.inbound.rest;

import de.householdmanager.adapters.inbound.rest.dto.IngredientResponse;
import de.householdmanager.adapters.inbound.rest.dto.RecipeImportProposalResponse;
import de.householdmanager.adapters.inbound.rest.dto.RecipeImportRequest;
import de.householdmanager.adapters.inbound.rest.dto.RecipeNoteRequest;
import de.householdmanager.adapters.inbound.rest.dto.RecipeNoteResponse;
import de.householdmanager.adapters.inbound.rest.dto.RecipeRequest;
import de.householdmanager.adapters.inbound.rest.dto.RecipeResponse;
import de.householdmanager.adapters.inbound.rest.dto.RecipeSummaryResponse;
import de.householdmanager.application.port.in.CurrentUserPort;
import de.householdmanager.application.port.in.RecipeUseCase;
import de.householdmanager.domain.model.RecipeCategory;
import de.householdmanager.domain.model.UserAccount;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Eingehender Adapter: HTTP → eingehender Port {@link RecipeUseCase}.
 *
 * <p>Der Adapter übersetzt nur. Der Import ist zweistufig: {@code import}
 * liefert den Vorschlag des Modells (es wird nichts gespeichert), {@code POST
 * /recipes} speichert die bestätigten Angaben (AC3).
 *
 * <p>Jede Anfrage verlangt eine angemeldete Person; ihre Mitgliedschaft
 * prüft der Use Case (403 ohne sie).
 */
@RestController
@RequestMapping("api/households/{householdId}/recipes")
@RequiredArgsConstructor
public class RecipeController {

    private final RecipeUseCase recipeUseCase;
    private final CurrentUserPort currentUserPort;

    @GetMapping
    public List<RecipeSummaryResponse> listRecipes(
            @PathVariable long householdId,
            @RequestParam(name = "q", required = false) String query,
            @RequestParam(name = "category", required = false) RecipeCategory category) {
        return recipeUseCase.listRecipes(currentUserId(), householdId, query, category).stream()
                .map(RecipeSummaryResponse::from)
                .toList();
    }

    @GetMapping("{recipeId}")
    public RecipeResponse getRecipe(@PathVariable long householdId, @PathVariable long recipeId) {
        return RecipeResponse.from(recipeUseCase.getRecipe(currentUserId(), householdId, recipeId));
    }

    /**
     * Der Vorschlag des Modells zur Bestätigung (AC1, AC2). Es wird nichts
     * gespeichert — erst die Bestätigung macht ein Rezept daraus (AC3).
     */
    @PostMapping("import")
    public RecipeImportProposalResponse proposeImport(
            @PathVariable long householdId, @Valid @RequestBody RecipeImportRequest request) {
        return RecipeImportProposalResponse.from(
                recipeUseCase.proposeImport(currentUserId(), householdId, request.sourceUrl()));
    }

    /** Die bestätigten Angaben ergeben ein Rezept (AC3, AC4). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RecipeResponse saveRecipe(@PathVariable long householdId, @Valid @RequestBody RecipeRequest request) {
        return RecipeResponse.from(
                recipeUseCase.saveRecipe(currentUserId(), householdId, request.toCommand()));
    }

    @DeleteMapping("{recipeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRecipe(@PathVariable long householdId, @PathVariable long recipeId) {
        recipeUseCase.deleteRecipe(currentUserId(), householdId, recipeId);
    }

    @GetMapping("{recipeId}/notes")
    public List<RecipeNoteResponse> listNotes(@PathVariable long householdId, @PathVariable long recipeId) {
        return recipeUseCase.listNotes(currentUserId(), householdId, recipeId).stream()
                .map(RecipeNoteResponse::from)
                .toList();
    }

    @PostMapping("{recipeId}/notes")
    @ResponseStatus(HttpStatus.CREATED)
    public RecipeNoteResponse addNote(@PathVariable long householdId, @PathVariable long recipeId,
                                      @Valid @RequestBody RecipeNoteRequest request) {
        return RecipeNoteResponse.from(
                recipeUseCase.addNote(currentUserId(), householdId, recipeId, request.text()));
    }

    private String currentUserId() {
        return currentUserPort.currentUser().map(UserAccount::id)
                .orElseThrow(AuthController.NotAuthenticatedException::new);
    }
}
