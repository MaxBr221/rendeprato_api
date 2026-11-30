package br.com.rendeprato.api.recipe;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Roteiro Culinario validado deterministicamente e vinculado a um Plano Semanal.
 */
public record WeeklyRecipeResponse(
        Long planId,
        RecipeMode mode,
        String title,
        String summary,
        String storageTip,
        String modelName,
        boolean cached,
        List<RecipeSectionResponse> sections,
        List<String> notes,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
