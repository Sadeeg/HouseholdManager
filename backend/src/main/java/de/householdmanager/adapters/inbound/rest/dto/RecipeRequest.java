package de.householdmanager.adapters.inbound.rest.dto;

import de.householdmanager.application.port.in.RecipeUseCase.IngredientCommand;
import de.householdmanager.application.port.in.RecipeUseCase.RecipeCommand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Eingehendes DTO: die bestätigten Angaben eines Rezepts (AC3).
 *
 * <p>Der Import ist ein Ganzes: die bestätigten Angaben ergeben ein Rezept.
 * Quelle und Titel sind Pflicht, die Basisportionenzahl ist mindestens 1.
 */
public record RecipeRequest(
        @NotBlank(message = "Eine Quell-URL ist erforderlich.")
        @Size(max = 1000, message = "Die Quell-URL ist zu lang.")
        String sourceUrl,
        @NotBlank(message = "Ein Titel ist erforderlich.")
        @Size(max = 300, message = "Der Titel ist zu lang.")
        String title,
        @Min(value = 1, message = "Die Basisportionenzahl muss mindestens 1 betragen.")
        int baseServings,
        @Min(value = 0, message = "Die aktive Zeit darf nicht negativ sein.")
        int activeMinutes,
        @Min(value = 0, message = "Die Gesamtzeit darf nicht negativ sein.")
        int totalMinutes,
        @Size(max = 2000, message = "Der Quellhinweis ist zu lang.")
        String sourceHint,
        @Valid List<IngredientRequest> ingredients,
        @Size(max = 20, message = "Zu viele Notizen.")
        List<@Size(max = 2000, message = "Die Notiz ist zu lang.") String> notes) {

    /** Die bestätigten Angaben als Auftrag an den Use Case. */
    public RecipeCommand toCommand() {
        List<IngredientCommand> commands = ingredients == null ? List.of() : ingredients.stream()
                .map(ingredient -> new IngredientCommand(ingredient.name(), ingredient.amount(),
                        ingredient.unit(), ingredient.note(), ingredient.price(), ingredient.category()))
                .toList();
        return new RecipeCommand(sourceUrl, title, baseServings, activeMinutes, totalMinutes,
                sourceHint, commands, notes);
    }
}
