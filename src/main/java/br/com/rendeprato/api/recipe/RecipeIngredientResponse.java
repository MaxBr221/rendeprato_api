package br.com.rendeprato.api.recipe;

/**
 * Ingrediente utilizado em uma etapa/refeicao vinculado estritamente a um foodId do Plano Semanal.
 */
public record RecipeIngredientResponse(
        Long foodId,
        String foodName,
        String portionNote
) {
}
