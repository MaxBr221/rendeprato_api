package br.com.rendeprato.api.plan;

import br.com.rendeprato.api.planner.GoalType;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Visao resumida de um Plano Semanal para listagem de historico.
 */
public record WeeklyPlanSummaryResponse(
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
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
