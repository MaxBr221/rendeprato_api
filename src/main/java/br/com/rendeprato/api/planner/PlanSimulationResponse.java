package br.com.rendeprato.api.planner;

import java.math.BigDecimal;
import java.util.List;

public record PlanSimulationResponse(
        GoalType goal,
        BigDecimal weeklyBudgetBrl,
        BigDecimal estimatedTotalBrl,
        BigDecimal remainingBudgetBrl,
        Integer targetDailyProteinGrams,
        BigDecimal estimatedDailyProteinGrams,
        BigDecimal estimatedDailyCalories,
        List<ShoppingBasketItemResponse> shoppingList,
        List<PantryItemUsedResponse> pantryItemsUsed,
        List<String> notes,
        Integer householdSize,
        BigDecimal perPersonDailyProteinGrams,
        BigDecimal perPersonWeeklyCostBrl
) {
    public PlanSimulationResponse(
            GoalType goal,
            BigDecimal weeklyBudgetBrl,
            BigDecimal estimatedTotalBrl,
            BigDecimal remainingBudgetBrl,
            Integer targetDailyProteinGrams,
            BigDecimal estimatedDailyProteinGrams,
            BigDecimal estimatedDailyCalories,
            List<ShoppingBasketItemResponse> shoppingList,
            List<PantryItemUsedResponse> pantryItemsUsed,
            List<String> notes
    ) {
        this(
                goal,
                weeklyBudgetBrl,
                estimatedTotalBrl,
                remainingBudgetBrl,
                targetDailyProteinGrams,
                estimatedDailyProteinGrams,
                estimatedDailyCalories,
                shoppingList,
                pantryItemsUsed,
                notes,
                1,
                estimatedDailyProteinGrams,
                estimatedTotalBrl);
    }
}
