package de.householdmanager.application.usecase;

import de.householdmanager.application.port.out.RecipeRepository;
import de.householdmanager.domain.model.Recipe;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Die schreibende Grenze der Rezepte — die Transaktion des Speicherns.
 *
 * <p>Die Use Case ({@code RecipeUseCaseImpl}) orchestriert und fragt das
 * Modell; das Schreiben passiert hier, in einer Transaktion. So liegt der
 * Modellaufruf vor der schreibenden Transaktion (Issue #45): ein langer
 * Modellaufruf darf keine Datenbanktransaktion offen halten.
 *
 * <p>Ein Rezept ist ein Ganzes: das Rezept, seine Zutaten und seine Notizen
 * entstehen oder gar nicht.
 */
@Service
@RequiredArgsConstructor
public class RecipeWriter {

    private final RecipeRepository recipeRepository;

    /** Speichert ein Rezept mit seinen Zutaten und Notizen. */
    @Transactional
    public Recipe save(Recipe recipe) {
        return recipeRepository.save(recipe);
    }
}
