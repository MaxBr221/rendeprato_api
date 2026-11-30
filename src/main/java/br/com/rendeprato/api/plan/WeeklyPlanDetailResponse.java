package br.com.rendeprato.api.plan;

import br.com.rendeprato.api.planner.GoalType;
import br.com.rendeprato.api.planner.PantryItemUsedResponse;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

/**
 * Detalhamento completo de um Plano Semanal salvo com suporte ao Modo Mercado.
 */
public record WeeklyPlanDetailResponse(
        Long id,
        String title,
        WeeklyPlanStatus status,
        GoalType goal,
        BigDecimal weeklyBudgetBrl,
        BigDecimal estimatedTotalBrl,
        BigDecimal checkedItemsTotalBrl,
        BigDecimal remainingBudgetBrl,
        boolean overBudget,
        int totalItemsCount,
        int checkedItemsCount,
        Integer targetDailyProteinGrams,
        BigDecimal estimatedDailyProteinGrams,
        BigDecimal estimatedDailyCalories,
        Set<String> excludedTags,
        List<WeeklyPlanItemResponse> items,
        List<PantryItemUsedResponse> pantryItemsUsed,
        List<String> notes,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
