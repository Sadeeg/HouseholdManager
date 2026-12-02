package de.householdmanager.adapters.outbound.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring-Data-Zugriff auf die Rezeptnotizen — Teil des ausgehenden Adapters.
 */
interface RecipeNoteJpaRepository extends JpaRepository<RecipeNoteJpaEntity, Long> {

    List<RecipeNoteJpaEntity> findAllByRecipeIdOrderByIdAsc(Long recipeId);
}
