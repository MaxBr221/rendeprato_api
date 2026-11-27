package br.com.rendeprato.api.food;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

public record FoodResponse(
        Long id,
        Integer tacoCode,
        String name,
        FoodCategory category,
        MarketSection marketSection,
        String unitLabel,
        Integer unitGrams,
        BigDecimal defaultPriceBrl,
        BigDecimal kcalPer100g,
        BigDecimal proteinPer100g,
        BigDecimal carbsPer100g,
        BigDecimal fatPer100g,
        BigDecimal fiberPer100g,
        BigDecimal proteinPerReal,
        List<String> restrictionTags
) {
    public static FoodResponse from(FoodItem item) {
        List<String> tags = (item.getRestrictionTags() == null || item.getRestrictionTags().isBlank())
                ? List.of()
                : Arrays.stream(item.getRestrictionTags().split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .toList();

        return new FoodResponse(
                item.getId(),
                item.getTacoCode(),
                item.getName(),
                item.getCategory(),
                item.getMarketSection(),
                item.getUnitLabel(),
                item.getUnitGrams(),
                item.getDefaultPriceBrl(),
                item.getKcalPer100g(),
                item.getProteinPer100g(),
                item.getCarbsPer100g(),
                item.getFatPer100g(),
                item.getFiberPer100g(),
                item.proteinPerReal(),
                tags);
    }
}
