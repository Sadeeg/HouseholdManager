package de.householdmanager.adapters.inbound.rest;

import de.householdmanager.adapters.inbound.rest.dto.MealPlanDraftResponse;
import de.householdmanager.adapters.inbound.rest.dto.MealPlanEntryReplacementRequest;
import de.householdmanager.adapters.inbound.rest.dto.MealPlanResponse;
import de.householdmanager.adapters.inbound.rest.dto.MealPlanServingsRequest;
import de.householdmanager.adapters.inbound.rest.dto.MealPlanSwapRequest;
import de.householdmanager.application.port.in.CurrentUserPort;
import de.householdmanager.application.port.in.MealPlanUseCase;
import de.householdmanager.domain.model.UserAccount;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Eingehender Adapter: HTTP → eingehender Port {@link MealPlanUseCase}.
 *
 * <p>Der Adapter übersetzt nur: der aktive Plan, die Entwürfe und die
 * Planbedienung (Abend ausfallen lassen, Abende tauschen, Gericht ersetzen).
 * Fehler kommen aus der Anwendung und werden im {@link GlobalExceptionHandler}
 * übersetzt — der Entwurf ohne Rezept oder mit Verstoß wird 409.
 */
@RestController
@RequestMapping("api/households/{householdId}/meal-plans")
@RequiredArgsConstructor
public class MealPlanController {

    private final MealPlanUseCase mealPlanUseCase;
    private final CurrentUserPort currentUserPort;

    /** Der aktive Plan — leer, wenn der Haushalt noch keinen Plan hat. */
    @GetMapping("active")
    public MealPlanResponse getActivePlan(@PathVariable long householdId) {
        return mealPlanUseCase.getActivePlan(currentUserId(), householdId)
                .map(MealPlanResponse::from)
                .orElse(null);
    }

    /** Ändert die Portionszahl oder ersetzt das Gericht eines Abends (AC52). */
    @PatchMapping("active/entries/{entryId}")
    public MealPlanResponse updateActiveEntry(@PathVariable long householdId, @PathVariable long entryId,
            @Valid @RequestBody MealPlanEntryReplacementRequest request) {
        String userId = currentUserId();
        if (request.recipeId() != null
                || (request.sourceUrl() != null && !request.sourceUrl().isBlank())) {
            mealPlanUseCase.replaceMeal(userId, householdId, entryId, request.recipeId(), request.sourceUrl());
        }
        if (request.servings() != null) {
            mealPlanUseCase.updateActiveServings(userId, householdId, entryId, request.servings());
        }
        return mealPlanUseCase.getActivePlan(userId, householdId)
                .map(MealPlanResponse::from)
                .orElse(null);
    }

    /** Markiert einen Abend als ausgefallen (AC35). */
    @PostMapping("active/entries/{entryId}/skip")
    public MealPlanResponse skipEvening(@PathVariable long householdId, @PathVariable long entryId) {
        return MealPlanResponse.from(
                mealPlanUseCase.skipEvening(currentUserId(), householdId, entryId));
    }

    /** Tauscht zwei Abende des aktiven Plans (AC34). */
    @PostMapping("active/swap")
    public MealPlanResponse swapEvenings(@PathVariable long householdId,
            @Valid @RequestBody MealPlanSwapRequest request) {
        return MealPlanResponse.from(mealPlanUseCase.swapEvenings(currentUserId(), householdId,
                request.firstEntryId(), request.secondEntryId()));
    }

    /** Die offenen Entwürfe des Haushalts (AC28). */
    @GetMapping("drafts")
    public List<MealPlanDraftResponse> listDrafts(@PathVariable long householdId) {
        return mealPlanUseCase.listDrafts(currentUserId(), householdId).stream()
                .map(MealPlanDraftResponse::from)
                .toList();
    }

    /** Ein Entwurf mit seinen Abenden und Verstößen. */
    @GetMapping("drafts/{draftId}")
    public MealPlanDraftResponse getDraft(@PathVariable long householdId, @PathVariable long draftId) {
        return MealPlanDraftResponse.from(mealPlanUseCase.getDraft(currentUserId(), householdId, draftId));
    }

    /** Erzeugt einen Entwurf (AC15). */
    @PostMapping("drafts")
    @ResponseStatus(HttpStatus.CREATED)
    public MealPlanDraftResponse createDraft(@PathVariable long householdId) {
        return MealPlanDraftResponse.from(mealPlanUseCase.createDraft(currentUserId(), householdId));
    }

    /** Ändert die Portionszahl eines Gerichts im Entwurf (AC19). */
    @PatchMapping("drafts/{draftId}/entries/{entryId}")
    public MealPlanDraftResponse updateDraftEntry(@PathVariable long householdId, @PathVariable long draftId,
            @PathVariable long entryId, @Valid @RequestBody MealPlanServingsRequest request) {
        return MealPlanDraftResponse.from(mealPlanUseCase.updateDraftServings(currentUserId(), householdId,
                draftId, entryId, request.servings()));
    }

    /** Übernimmt das fehlende Rezept eines Entwurfsabends (AC21). */
    @PostMapping("drafts/{draftId}/entries/{entryId}/recipe")
    public MealPlanDraftResponse importDraftRecipe(@PathVariable long householdId, @PathVariable long draftId,
            @PathVariable long entryId) {
        return MealPlanDraftResponse.from(
                mealPlanUseCase.importDraftRecipe(currentUserId(), householdId, draftId, entryId));
    }

    /** Gibt den Entwurf frei (AC32) — gesperrt, solange ein Rezept fehlt oder ein Verstoß offen ist. */
    @PostMapping("drafts/{draftId}/release")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void releaseDraft(@PathVariable long householdId, @PathVariable long draftId) {
        mealPlanUseCase.releaseDraft(currentUserId(), householdId, draftId);
    }

    /** Verwirft den Entwurf (AC30). */
    @PostMapping("drafts/{draftId}/discard")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void discardDraft(@PathVariable long householdId, @PathVariable long draftId) {
        mealPlanUseCase.discardDraft(currentUserId(), householdId, draftId);
    }

    private String currentUserId() {
        return currentUserPort.currentUser().map(UserAccount::id)
                .orElseThrow(AuthController.NotAuthenticatedException::new);
    }
}
