package br.com.rendeprato.api.recipe;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WeeklyPlanRecipeRepository extends JpaRepository<WeeklyPlanRecipe, Long> {

    Optional<WeeklyPlanRecipe> findByPlanIdAndMode(Long planId, RecipeMode mode);

    Optional<WeeklyPlanRecipe> findFirstByPlanIdOrderByUpdatedAtDesc(Long planId);
}
