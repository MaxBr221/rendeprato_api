package br.com.rendeprato.api.recipe;

import java.util.List;

/**
 * Bloco ou dia do Roteiro Culinario (ex.: Lote Proteinas ou Segunda-feira).
 */
public record RecipeSectionResponse(
        String title,
        String scheduleLabel,
        Integer prepMinutes,
        List<RecipeIngredientResponse> ingredients,
        List<String> steps
) {
}
