package br.com.rendeprato.api.planner;

/**
 * Projecao enxuta de (foodId, availableGrams) para carregamento rapido da Despensa na simulacao.
 */
public record UserPantryEntry(Long foodId, Integer availableGrams) {
}
