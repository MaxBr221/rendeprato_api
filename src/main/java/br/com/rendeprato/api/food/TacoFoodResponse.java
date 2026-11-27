package br.com.rendeprato.api.food;

import java.math.BigDecimal;

public record TacoFoodResponse(
        Integer tacoCode,
        String description,
        String tacoCategory,
        BigDecimal kcalPer100g,
        BigDecimal proteinPer100g,
        BigDecimal carbsPer100g,
        BigDecimal fatPer100g,
        BigDecimal fiberPer100g,
        BigDecimal sodiumMgPer100g
) {
    public static TacoFoodResponse from(TacoFood item) {
        return new TacoFoodResponse(
                item.getTacoCode(),
                item.getDescription(),
                item.getTacoCategory(),
                item.getKcalPer100g(),
                item.getProteinPer100g(),
                item.getCarbsPer100g(),
                item.getFatPer100g(),
                item.getFiberPer100g(),
                item.getSodiumMgPer100g());
    }
}
