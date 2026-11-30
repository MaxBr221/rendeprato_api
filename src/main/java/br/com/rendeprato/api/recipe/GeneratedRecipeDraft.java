package br.com.rendeprato.api.recipe;

import java.util.List;

/**
 * Estrutura bruta retornada pelo provedor de IA antes da validacao deterministica em Java.
 */
public record GeneratedRecipeDraft(
        String title,
        String summary,
        String storageTip,
        List<GeneratedSection> sections,
        String modelName
) {

    public record GeneratedSection(
            String title,
            String scheduleLabel,
            Integer prepMinutes,
            List<GeneratedIngredient> ingredients,
            List<String> steps
    ) {
    }

    public record GeneratedIngredient(
            Long foodId,
            String portionNote
    ) {
    }
}
