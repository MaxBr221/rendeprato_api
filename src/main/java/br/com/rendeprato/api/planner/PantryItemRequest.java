package br.com.rendeprato.api.planner;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Item disponivel na Despensa informado em gramas para simulacao ou persistencia.
 */
public record PantryItemRequest(
        @Schema(description = "Identificador do Alimento Compravel", example = "1")
        @NotNull(message = "Informe o identificador do alimento na despensa.")
        @Positive(message = "O identificador do alimento na despensa deve ser positivo.")
        Long foodId,

        @Schema(description = "Quantidade disponivel em casa em gramas", example = "500")
        @NotNull(message = "Informe a quantidade disponivel em gramas.")
        @Min(value = 1, message = "A quantidade na despensa deve ser de pelo menos 1g.")
        @Max(value = 50000, message = "A quantidade na despensa deve ser de no maximo 50000g.")
        Integer availableGrams
) {
}
