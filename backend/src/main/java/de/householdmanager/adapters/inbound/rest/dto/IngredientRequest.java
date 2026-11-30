package de.householdmanager.adapters.inbound.rest.dto;

import de.householdmanager.domain.model.RecipeCategory;
import java.math.BigDecimal;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Eingehendes DTO: eine bestätigte Zutat beim Speichern eines Rezepts.
 *
 * <p>Menge und Preis sind optional (die Quelle nennt sie nicht immer); die
 * Abteilung gehört dazu, weil die Einkaufsliste danach gruppiert.
 */
public record IngredientRequest(
        @NotBlank(message = "Eine Zutat braucht einen Namen.")
        @Size(max = 200, message = "Der Name der Zutat ist zu lang.")
        String name,
        BigDecimal amount,
        @Size(max = 50, message = "Die Einheit ist zu lang.")
        String unit,
        @Size(max = 500, message = "Der Hinweis ist zu lang.")
        String note,
        BigDecimal price,
        RecipeCategory category) {
}
