package br.com.rendeprato.api.plan;

import br.com.rendeprato.api.planner.GoalType;
import br.com.rendeprato.api.planner.PantryItemUsedResponse;
import br.com.rendeprato.api.recipe.WeeklyRecipeResponse;
import java.math.BigDecimal;
import java.util.List;

/**
 * Snapshot publico somente leitura de um Plano Semanal compartilhado por token, sem dados pessoais do usuario.
 */
public record SharedPlanResponse(
        String title,
        GoalType goal,
        String headline,
        BigDecimal estimatedTotalBrl,
        BigDecimal estimatedDailyProteinGrams,
        BigDecimal estimatedDailyCalories,
        List<WeeklyPlanItemResponse> items,
        List<PantryItemUsedResponse> pantryItemsUsed,
        WeeklyRecipeResponse recipe,
        List<String> notes
) {
}
