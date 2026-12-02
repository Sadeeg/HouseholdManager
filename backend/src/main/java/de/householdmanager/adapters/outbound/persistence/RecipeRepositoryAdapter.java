package de.householdmanager.adapters.outbound.persistence;

import de.householdmanager.application.port.out.RecipeRepository;
import de.householdmanager.domain.model.Recipe;
import de.householdmanager.domain.model.RecipeIngredient;
import de.householdmanager.domain.model.RecipeNote;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/**
 * Ausgehender Adapter: setzt den ausgehenden Port {@link RecipeRepository}
 * auf JPA um — Rezepte, Zutaten und Notizen.
 *
 * <p>Hier — und nur hier — wird zwischen Persistenzmodell und Fachmodell
 * übersetzt. Die Zutaten und Notizen hängen über {@code recipe_id} am Rezept;
 * die Zuordnung entsteht beim Speichern.
 */
@Repository
@RequiredArgsConstructor
public class RecipeRepositoryAdapter implements RecipeRepository {

    private final RecipeJpaRepository recipeJpaRepository;
    private final RecipeIngredientJpaRepository recipeIngredientJpaRepository;
    private final RecipeNoteJpaRepository recipeNoteJpaRepository;

    @Override
    public Optional<Recipe> findById(long householdId, long recipeId) {
        return recipeJpaRepository.findByIdAndHouseholdId(recipeId, householdId).map(this::toDomain);
    }

    @Override
    public List<Recipe> findByHousehold(long householdId) {
        return recipeJpaRepository.findAllByHouseholdIdOrderByIdAsc(householdId).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public boolean existsBySourceUrl(long householdId, String sourceUrl) {
        return recipeJpaRepository.existsByHouseholdIdAndSourceUrl(householdId, sourceUrl);
    }

    @Override
    public Optional<Recipe> findBySourceUrl(long householdId, String sourceUrl) {
        return recipeJpaRepository.findByHouseholdIdAndSourceUrl(householdId, sourceUrl).map(this::toDomain);
    }

    @Override
    public Recipe save(Recipe recipe) {
        RecipeJpaEntity entity = recipe.id() == null ? newEntity(recipe) : updateExisting(recipe);
        RecipeJpaEntity saved = recipeJpaRepository.save(entity);
        saveIngredients(saved.getId(), saved.getHouseholdId(), recipe.ingredients(), saved.getCreatedAt());
        saveNotes(saved.getId(), saved.getHouseholdId(), recipe.notes());
        return toDomain(saved);
    }

    @Override
    public boolean isUsedInActivePlanOrOpenDraft(long householdId, long recipeId) {
        return recipeJpaRepository.isUsedInActivePlanOrOpenDraft(householdId, recipeId);
    }

    @Override
    public void delete(long householdId, long recipeId) {
        recipeJpaRepository.findByIdAndHouseholdId(recipeId, householdId)
                .ifPresent(recipeJpaRepository::delete);
    }

    @Override
    public RecipeNote addNote(long householdId, long recipeId, String text, Instant createdAt) {
        RecipeJpaEntity recipe = recipeJpaRepository.findByIdAndHouseholdId(recipeId, householdId)
                .orElseThrow(() -> new IllegalStateException("Rezept nicht gefunden: " + recipeId));
        RecipeNoteJpaEntity note = recipeNoteJpaRepository.save(RecipeNoteJpaEntity.builder()
                .recipeId(recipe.getId())
                .householdId(recipe.getHouseholdId())
                .text(text)
                .createdAt(createdAt == null ? recipe.getCreatedAt() : createdAt)
                .build());
        return toDomain(note);
    }

    // --- Mapping ---------------------------------------------------------------------

    private RecipeJpaEntity newEntity(Recipe recipe) {
        return RecipeJpaEntity.builder()
                .householdId(recipe.householdId())
                .sourceUrl(recipe.sourceUrl())
                .title(recipe.title())
                .baseServings(recipe.baseServings())
                .activeMinutes(recipe.activeMinutes())
                .totalMinutes(recipe.totalMinutes())
                .sourceHint(recipe.sourceHint())
                .createdAt(recipe.createdAt())
                .build();
    }

    private RecipeJpaEntity updateExisting(Recipe recipe) {
        RecipeJpaEntity entity = recipeJpaRepository.findById(recipe.id())
                .orElseThrow(() -> new IllegalStateException("Rezept nicht gefunden: " + recipe.id()));
        entity.setSourceUrl(recipe.sourceUrl());
        entity.setTitle(recipe.title());
        entity.setBaseServings(recipe.baseServings());
        entity.setActiveMinutes(recipe.activeMinutes());
        entity.setTotalMinutes(recipe.totalMinutes());
        entity.setSourceHint(recipe.sourceHint());
        // createdAt bleibt unangetastet — der Zeitstempel entsteht beim Anlegen.
        recipeIngredientJpaRepository.deleteAll(recipeIngredientJpaRepository.findAllByRecipeIdOrderByPositionAsc(recipe.id()));
        recipeNoteJpaRepository.deleteAll(recipeNoteJpaRepository.findAllByRecipeIdOrderByIdAsc(recipe.id()));
        return entity;
    }

    private void saveIngredients(Long recipeId, Long householdId, List<RecipeIngredient> ingredients,
            Instant createdAt) {
        for (RecipeIngredient ingredient : ingredients) {
            recipeIngredientJpaRepository.save(RecipeIngredientJpaEntity.builder()
                    .recipeId(recipeId)
                    .householdId(householdId)
                    .name(ingredient.name())
                    .amount(ingredient.amount())
                    .unit(ingredient.unit())
                    .note(ingredient.note())
                    .price(ingredient.price())
                    .category(ingredient.category())
                    .position(ingredient.position())
                    .createdAt(createdAt)
                    .build());
        }
    }

    private void saveNotes(Long recipeId, Long householdId, List<RecipeNote> notes) {
        for (RecipeNote note : notes) {
            recipeNoteJpaRepository.save(RecipeNoteJpaEntity.builder()
                    .recipeId(recipeId)
                    .householdId(householdId)
                    .text(note.text())
                    .createdAt(note.createdAt())
                    .build());
        }
    }
    private Recipe toDomain(RecipeJpaEntity entity) {
        List<RecipeIngredient> ingredients = recipeIngredientJpaRepository
                .findAllByRecipeIdOrderByPositionAsc(entity.getId()).stream()
                .map(this::toDomain)
                .toList();
        List<RecipeNote> notes = recipeNoteJpaRepository.findAllByRecipeIdOrderByIdAsc(entity.getId()).stream()
                .map(this::toDomain)
                .toList();
        return new Recipe(entity.getId(), entity.getHouseholdId(), entity.getSourceUrl(), entity.getTitle(),
                entity.getBaseServings(), entity.getActiveMinutes(), entity.getTotalMinutes(),
                entity.getSourceHint(), ingredients, notes, entity.getCreatedAt());
    }

    private RecipeIngredient toDomain(RecipeIngredientJpaEntity entity) {
        return new RecipeIngredient(entity.getId(), entity.getRecipeId(), entity.getName(),
                entity.getAmount(), entity.getUnit(), entity.getNote(), entity.getPrice(),
                entity.getCategory(), entity.getPosition());
    }

    private RecipeNote toDomain(RecipeNoteJpaEntity entity) {
        return new RecipeNote(entity.getId(), entity.getRecipeId(), entity.getText(), entity.getCreatedAt());
    }
}
