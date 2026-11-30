package br.com.rendeprato.api.planner;

import br.com.rendeprato.api.food.FoodCategory;
import java.math.BigDecimal;

/**
 * Alternativa compativel sugerida para Troca Economica com impacto em R$, proteina e calorias.
 */
public record SubstitutionOptionResponse(
        Long foodId,
        String name,
        FoodCategory category,
        String marketSection,
        Integer suggestedQuantity,
        String unitLabel,
        BigDecimal unitPriceBrl,
        BigDecimal totalPriceBrl,
        BigDecimal priceDeltaBrl,
        BigDecimal totalProteinGrams,
        BigDecimal proteinDeltaGrams,
        BigDecimal totalCalories,
        BigDecimal calorieDelta,
        boolean cheaper
) {
}
