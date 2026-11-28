package br.com.rendeprato.api.food;

import java.math.BigDecimal;

/**
 * Projecao enxuta de (foodId, priceBrl) para carregamento rapido na simulacao.
 */
public record UserFoodPriceEntry(Long foodId, BigDecimal priceBrl) {
}
