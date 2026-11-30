package de.householdmanager.adapters.inbound.rest;

import de.householdmanager.domain.model.DraftNotReleasableException;
import de.householdmanager.domain.model.DuplicateRecipeSourceException;
import de.householdmanager.domain.model.HouseholdNotFoundException;
import de.householdmanager.domain.model.InvalidHouseholdNameException;
import de.householdmanager.domain.model.InvalidLabelNameException;
import de.householdmanager.domain.model.InvalidRecipeException;
import de.householdmanager.domain.model.InvalidShoppingListItemException;
import de.householdmanager.domain.model.InvalidTaskTitleException;
import de.householdmanager.domain.model.InvalidWasteCalendarUrlException;
import de.householdmanager.domain.model.MealPlanDraftNotFoundException;
import de.householdmanager.domain.model.MembershipRequiredException;
import de.householdmanager.domain.model.ModelUnavailableException;
import de.householdmanager.domain.model.NotChatOwnerException;
import de.householdmanager.domain.model.NotHouseholdAdminException;
import de.householdmanager.domain.model.PantryStockExceededException;
import de.householdmanager.domain.model.PantryStockNotFoundException;
import de.householdmanager.domain.model.RecipeImportFailedException;
import de.householdmanager.domain.model.RecipeInUseException;
import de.householdmanager.domain.model.RecipeNotFoundException;
import de.householdmanager.domain.model.ShoppingListItemNotFoundException;
import de.householdmanager.domain.model.TaskNotFoundException;
import de.householdmanager.domain.model.TelegramChatNotFoundException;
import de.householdmanager.domain.model.UserDirectoryUnavailableException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Fehlerübersetzung des REST-Adapters: Fehler aus der Anwendung werden hier
 * ins HTTP-Format übersetzt.
 *
 * <p>Die Zuordnung folgt dem API-Vertrag aus Issue #1: Fachfehler der
 * Eingabe → 400, fehlende Mitgliedschaft oder Leitung → 403, nicht
 * gefunden → 404. {@link IllegalArgumentException} ist seit Issue #1 ein
 * gültiger Eingabefehler der Anwendung (z. B. unbekannte Person,
 * Entfernung der Haushaltsleitung) und wird ebenfalls 400.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(InvalidHouseholdNameException.class)
    public ProblemDetail handleInvalidName(InvalidHouseholdNameException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, exception.getMessage());
        problem.setTitle("Ungültiger Haushaltsname");
        return problem;
    }

    @ExceptionHandler(InvalidTaskTitleException.class)
    public ProblemDetail handleInvalidTaskTitle(InvalidTaskTitleException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, exception.getMessage());
        problem.setTitle("Ungültiger Aufgabentitel");
        return problem;
    }

    @ExceptionHandler(InvalidLabelNameException.class)
    public ProblemDetail handleInvalidLabelName(InvalidLabelNameException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, exception.getMessage());
        problem.setTitle("Ungültiger Labelname");
        return problem;
    }

    @ExceptionHandler(InvalidWasteCalendarUrlException.class)
    public ProblemDetail handleInvalidWasteCalendarUrl(InvalidWasteCalendarUrlException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, exception.getMessage());
        problem.setTitle("Ungültige ICS-Adresse");
        return problem;
    }

    /**
     * Das Nutzerverzeichnis (Nextcloud) ist nicht erreichbar — ein technischer
     * Ausfall, kein Eingabefehler. 503, damit der Client den Ausfall vom Fall
     * „keine Treffer" unterscheiden kann (Issue #21).
     */
    @ExceptionHandler(UserDirectoryUnavailableException.class)
    public ProblemDetail handleUserDirectoryUnavailable(UserDirectoryUnavailableException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
        problem.setTitle("Nutzerverzeichnis nicht erreichbar");
        return problem;
    }

    @ExceptionHandler(MembershipRequiredException.class)
    public ProblemDetail handleMembershipRequired(MembershipRequiredException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.FORBIDDEN, exception.getMessage());
        problem.setTitle("Kein Zugang");
        return problem;
    }

    @ExceptionHandler(NotHouseholdAdminException.class)
    public ProblemDetail handleNotHouseholdAdmin(NotHouseholdAdminException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.FORBIDDEN, exception.getMessage());
        problem.setTitle("Nicht die Haushaltsleitung");
        return problem;
    }

    /**
     * Die Verbindung gehört einer anderen Person — nur die freischaltende
     * Person darf sie trennen (AC14).
     */
    @ExceptionHandler(NotChatOwnerException.class)
    public ProblemDetail handleNotChatOwner(NotChatOwnerException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.FORBIDDEN, exception.getMessage());
        problem.setTitle("Nicht die freischaltende Person");
        return problem;
    }

    @ExceptionHandler({TaskNotFoundException.class, HouseholdNotFoundException.class,
            TelegramChatNotFoundException.class, RecipeNotFoundException.class,
            MealPlanDraftNotFoundException.class, ShoppingListItemNotFoundException.class,
            PantryStockNotFoundException.class})
    public ProblemDetail handleNotFound(RuntimeException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.NOT_FOUND, exception.getMessage());
        problem.setTitle("Nicht gefunden");
        return problem;
    }

    /**
     * Das Rezept steht in einem aktiven Plan oder in einem offenen Entwurf —
     * das Löschen ist gesperrt (AC51).
     */
    @ExceptionHandler(RecipeInUseException.class)
    public ProblemDetail handleRecipeInUse(RecipeInUseException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT, exception.getMessage());
        problem.setTitle("Rezept wird noch gebraucht");
        return problem;
    }

    /**
     * Der Entwurf ist noch nicht freigebbar: ein Rezept fehlt oder ein Verstoß
     * ist offen (AC22, AC25).
     */
    @ExceptionHandler(DraftNotReleasableException.class)
    public ProblemDetail handleDraftNotReleasable(DraftNotReleasableException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT, exception.getMessage());
        problem.setTitle("Entwurf nicht freigebbar");
        return problem;
    }

    /**
     * Der eigene Einkaufsartikel ist unbrauchbar — z. B. ohne Bezeichnung
     * (AC46).
     */
    @ExceptionHandler(InvalidShoppingListItemException.class)
    public ProblemDetail handleInvalidShoppingListItem(InvalidShoppingListItemException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, exception.getMessage());
        problem.setTitle("Ungültiger Einkaufsartikel");
        return problem;
    }

    /**
     * Die Verbrauchsbuchung bucht mehr ab, als vorhanden ist — der Artikel wird
     * benannt (AC49).
     */
    @ExceptionHandler(PantryStockExceededException.class)
    public ProblemDetail handlePantryStockExceeded(PantryStockExceededException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, exception.getMessage());
        problem.setTitle("Bestand reicht nicht");
        return problem;
    }

    /**
     * Die Quell-URL ist im Haushalt schon vergeben (AC8) — eine Doppelablage,
     * kein Eingabefehler.
     */
    @ExceptionHandler(DuplicateRecipeSourceException.class)
    public ProblemDetail handleDuplicateRecipeSource(DuplicateRecipeSourceException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT, exception.getMessage());
        problem.setTitle("Quelle bereits gespeichert");
        return problem;
    }

    /**
     * Die Angaben eines Rezepts sind ungültig — 400.
     */
    @ExceptionHandler(InvalidRecipeException.class)
    public ProblemDetail handleInvalidRecipe(InvalidRecipeException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, exception.getMessage());
        problem.setTitle("Ungültige Rezeptangaben");
        return problem;
    }

    /**
     * Kein Modellzugang (kein Schlüssel hinterlegt oder das Modell nicht
     * erreichbar) — ein fehlender Zugang, kein Eingabefehler. 503, damit die
     * Oberfläche den Ausfall vom Fall „kein Ergebnis" unterscheiden kann.
     */
    @ExceptionHandler(ModelUnavailableException.class)
    public ProblemDetail handleModelUnavailable(ModelUnavailableException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
        problem.setTitle("Kein Modellzugang");
        return problem;
    }

    /**
     * Die Rezeptquelle ist nicht lesbar — die Übernahme ist fehlgeschlagen.
     * Die Meldung bleibt allgemein: Quelltext und Modellantwort erscheinen
     * nie in der Antwort (AC7).
     */
    @ExceptionHandler(RecipeImportFailedException.class)
    public ProblemDetail handleRecipeImportFailed(RecipeImportFailedException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
        problem.setTitle("Übernahme fehlgeschlagen");
        return problem;
    }

    /**
     * Eingabefehler der Anwendung (unbekannte Person, unzulässige Aktion).
     * Programmiertechnische {@code IllegalStateException} bleiben 500.
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                exception.getMessage() == null ? "Ungültige Anfrage" : exception.getMessage());
        problem.setTitle("Ungültige Anfrage");
        return problem;
    }

    @ExceptionHandler(AuthController.NotAuthenticatedException.class)
    public ProblemDetail handleNotAuthenticated(AuthController.NotAuthenticatedException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.UNAUTHORIZED, "Nicht angemeldet.");
        problem.setTitle("Nicht angemeldet");
        return problem;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException exception) {
        String detail = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .findFirst()
                .orElse("Ungültige Anfrage");
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
        problem.setTitle("Ungültige Anfrage");
        return problem;
    }
}
