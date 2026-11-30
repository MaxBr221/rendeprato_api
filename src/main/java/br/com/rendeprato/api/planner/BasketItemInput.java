package br.com.rendeprato.api.planner;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Item e quantidade atualmente presentes na Cesta Semanal antes da troca.
 */
public record BasketItemInput(
        @Schema(description = "Identificador do Alimento Compravel", example = "1")
        @NotNull(message = "Informe o identificador do alimento da cesta.")
        @Positive(message = "O identificador do alimento da cesta deve ser positivo.")
        Long foodId,

        @Schema(description = "Quantidade em unidades comerciais inteiras", example = "1")
        @NotNull(message = "Informe a quantidade do alimento na cesta.")
        @Min(value = 1, message = "A quantidade na cesta deve ser de pelo menos 1 unidade.")
        @Max(value = 20, message = "A quantidade na cesta deve ser de no maximo 20 unidades.")
        Integer quantity
) {
}
