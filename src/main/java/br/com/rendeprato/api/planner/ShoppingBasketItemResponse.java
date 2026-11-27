package br.com.rendeprato.api.planner;

import br.com.rendeprato.api.food.FoodCategory;
import java.math.BigDecimal;

public record ShoppingBasketItemResponse(
        Long foodId,
        String name,
        FoodCategory category,
        String marketSection,
        Integer quantity,
        String unitLabel,
        BigDecimal unitPriceBrl,
        BigDecimal totalPriceBrl,
        BigDecimal totalProteinGrams,
        BigDecimal totalCalories
) {
}
