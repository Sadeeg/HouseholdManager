package de.householdmanager.adapters.outbound.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring-Data-Zugriff auf die Rezeptzutaten — Teil des ausgehenden Adapters.
 */
interface RecipeIngredientJpaRepository extends JpaRepository<RecipeIngredientJpaEntity, Long> {

    List<RecipeIngredientJpaEntity> findAllByRecipeIdOrderByPositionAsc(Long recipeId);
}
