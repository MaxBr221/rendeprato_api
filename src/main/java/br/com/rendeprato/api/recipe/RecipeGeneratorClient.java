package br.com.rendeprato.api.recipe;

/**
 * Porta de integracao com o provedor de IA generativa para montagem de Roteiro Culinario.
 */
public interface RecipeGeneratorClient {

    GeneratedRecipeDraft generate(RecipeGenerationCommand command);
}
