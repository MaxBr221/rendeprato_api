package br.com.rendeprato.api.planner;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Requisicao para aplicar uma Troca Economica em 1 clique sobre a Cesta Semanal atual.
 */
public record BasketSwapRequest(
        @Schema(description = "Orcamento semanal maximo em Reais (R$)", example = "130.00")
        @NotNull(message = "Informe o orcamento semanal em Reais.")
        @DecimalMin(value = "30.00", message = "O orcamento semanal minimo e R$ 30,00.")
        @DecimalMax(value = "5000.00", message = "O orcamento semanal maximo e R$ 5000,00.")
        @Digits(integer = 4, fraction = 2, message = "O orcamento semanal deve ter no maximo 2 casas decimais.")
        BigDecimal weeklyBudgetBrl,

        @Schema(description = "Objetivo nutricional do planejamento", example = "HIPERTROFIA")
        @NotNull(message = "Informe o objetivo do planejamento.")
        GoalType goal,

        @Schema(description = "Meta diaria opcional de proteinas em gramas", example = "120")
        @Min(value = 30, message = "Meta proteica minima e 30g/dia.")
        @Max(value = 350, message = "Meta proteica maxima e 350g/dia.")
        Integer dailyProteinTargetGrams,

        @Schema(description = "Tags de restricao alimentar e nutricional ativas")
        List<String> excludedTags,

        @Schema(description = "Mapa opcional de Precos Personalizados pontuais (foodId -> preco em R$)")
        Map<Long, BigDecimal> customPricesBrl,

        @Schema(description = "Lista opcional de itens na Despensa em gramas")
        @Size(max = 200, message = "A despensa suporta no maximo 200 itens.")
        List<@Valid @NotNull(message = "Item da despensa nao pode ser nulo.") PantryItemRequest> pantryItems,

        @Schema(description = "Itens atualmente presentes na lista de compras da cesta")
        @NotEmpty(message = "Informe ao menos um item na cesta atual.")
        @Size(max = 200, message = "A cesta suporta no maximo 200 itens.")
        List<@Valid @NotNull(message = "Item da cesta nao pode ser nulo.") BasketItemInput> currentBasket,

        @Schema(description = "Identificador do alimento a ser substituido", example = "1")
        @NotNull(message = "Informe o alimento de origem a substituir.")
        @Positive(message = "O identificador do alimento de origem deve ser positivo.")
        Long fromFoodId,

        @Schema(description = "Identificador do alimento substituto escolhido", example = "2")
        @NotNull(message = "Informe o alimento substituto.")
        @Positive(message = "O identificador do alimento substituto deve ser positivo.")
        Long toFoodId,

        @Schema(description = "Unidades do alimento substituto que entrarao no lugar do item removido (somadas a eventual quantidade ja presente na cesta, respeitando o teto semanal)")
        @Min(value = 1, message = "A quantidade substituta deve ser de pelo menos 1 unidade.")
        @Max(value = 20, message = "A quantidade substituta deve ser de no maximo 20 unidades.")
        Integer targetQuantity
) {
}
