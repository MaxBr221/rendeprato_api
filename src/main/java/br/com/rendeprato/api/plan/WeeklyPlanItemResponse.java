package br.com.rendeprato.api.plan;

import br.com.rendeprato.api.food.FoodCategory;
import java.math.BigDecimal;

/**
 * Representacao de um item de compra do Plano Semanal com estado do Modo Mercado.
 */
public record WeeklyPlanItemResponse(
        Long id,
        Long foodId,
        String name,
        FoodCategory category,
        String marketSection,
        Integer quantity,
        String unitLabel,
        BigDecimal unitPriceBrl,
        BigDecimal totalPriceBrl,
        BigDecimal totalProteinGrams,
        BigDecimal totalCalories,
        boolean checked
) {
}
