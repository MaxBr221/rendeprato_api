package br.com.rendeprato.api.recipe;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Parametros opcionais para gerar ou recuperar o Roteiro Culinario de um Plano Semanal.
 */
public record GenerateRecipeRequest(
        @Schema(description = "Modo de organizacao (MARMITAS_LOTE ou CARDAPIO_7_DIAS; padrao MARMITAS_LOTE)", example = "MARMITAS_LOTE")
        RecipeMode mode,

        @Schema(description = "Quando true, ignora o cache salvo e solicita nova geracao ao Gemini", example = "false")
        Boolean forceRegenerate
) {
}
