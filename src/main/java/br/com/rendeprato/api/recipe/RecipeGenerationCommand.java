package br.com.rendeprato.api.recipe;

import br.com.rendeprato.api.planner.GoalType;
import java.util.List;
import java.util.Set;

/**
 * Entrada fechada enviada ao gerador de IA com apenas os alimentos presentes no Plano Semanal.
 */
public record RecipeGenerationCommand(
        String planTitle,
        GoalType goal,
        RecipeMode mode,
        Set<String> excludedTags,
        List<AllowedPlanFood> allowedFoods
) {

    public record AllowedPlanFood(
            Long foodId,
            String name,
            String category,
            Integer totalGrams,
            String unitLabel
    ) {
    }
}
