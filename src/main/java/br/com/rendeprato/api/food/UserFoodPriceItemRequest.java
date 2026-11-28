package br.com.rendeprato.api.food;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/**
 * Item individual de Preco Personalizado enviado em lote pelo usuario autenticado.
 */
public record UserFoodPriceItemRequest(
        @NotNull(message = "Informe o identificador do alimento.")
        @Positive(message = "O identificador do alimento deve ser positivo.")
        Long foodId,

        @NotNull(message = "Informe o preco personalizado em Reais.")
        @DecimalMin(value = "0.01", message = "O preco personalizado deve ser maior que zero.")
        @DecimalMax(value = "5000.00", message = "O preco personalizado deve ser de no maximo R$ 5000,00.")
        @Digits(integer = 8, fraction = 2, message = "O preco personalizado deve ter no maximo 2 casas decimais.")
        BigDecimal priceBrl
) {
}
