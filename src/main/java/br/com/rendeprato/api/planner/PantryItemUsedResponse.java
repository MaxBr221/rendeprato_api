package br.com.rendeprato.api.planner;

import br.com.rendeprato.api.food.FoodCategory;
import java.math.BigDecimal;

/**
 * Item da Despensa efetivamente aproveitado na Cesta Semanal a custo R$ 0,00.
 */
public record PantryItemUsedResponse(
        Long foodId,
        String name,
        FoodCategory category,
        Integer availableGrams,
        BigDecimal totalProteinGrams,
        BigDecimal totalCalories
) {
}
