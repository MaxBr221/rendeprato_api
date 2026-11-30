package br.com.rendeprato.api.plan;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/**
 * Item de compra a persistir em um novo Plano Semanal.
 */
public record CreatePlanItemRequest(
        @Schema(description = "Identificador do Alimento Compravel", example = "1")
        @NotNull(message = "Informe o identificador do alimento.")
        @Positive(message = "O identificador do alimento deve ser positivo.")
        Long foodId,

        @Schema(description = "Quantidade em unidades comerciais inteiras", example = "2")
        @NotNull(message = "Informe a quantidade do alimento.")
        @Min(value = 1, message = "A quantidade deve ser de pelo menos 1 unidade.")
        @Max(value = 20, message = "A quantidade deve ser de no maximo 20 unidades.")
        Integer quantity,

        @Schema(description = "Preco unitario opcional em Reais (quando omitido, usa o Preco Personalizado salvo ou o Preco de Referencia)", example = "21.90")
        @DecimalMin(value = "0.01", message = "O preco unitario deve ser maior que zero.")
        @DecimalMax(value = "5000.00", message = "O preco unitario deve ser de no maximo R$ 5000,00.")
        @Digits(integer = 8, fraction = 2, message = "O preco unitario deve ter no maximo 2 casas decimais.")
        BigDecimal unitPriceBrl
) {
}
