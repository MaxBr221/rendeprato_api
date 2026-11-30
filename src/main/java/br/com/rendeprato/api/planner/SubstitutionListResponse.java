package br.com.rendeprato.api.planner;

import br.com.rendeprato.api.food.FoodCategory;
import java.math.BigDecimal;
import java.util.List;

/**
 * Resposta de consulta de alternativas de Troca Economica para um item da Cesta Semanal.
 */
public record SubstitutionListResponse(
        Long targetFoodId,
        String targetFoodName,
        FoodCategory category,
        Integer currentQuantity,
        BigDecimal currentTotalPriceBrl,
        List<SubstitutionOptionResponse> alternatives,
        String message
) {
}
