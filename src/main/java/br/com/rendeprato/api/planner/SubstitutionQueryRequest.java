package br.com.rendeprato.api.planner;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Requisicao para listar alternativas de Troca Economica para um item da cesta.
 */
public record SubstitutionQueryRequest(
        @Schema(description = "Identificador do alimento atual que se deseja substituir", example = "1")
        @NotNull(message = "Informe o identificador do alimento alvo.")
        @Positive(message = "O identificador do alimento alvo deve ser positivo.")
        Long targetFoodId,

        @Schema(description = "Quantidade de unidades comerciais atualmente na cesta (padrao 1)", example = "1")
        @Min(value = 1, message = "A quantidade atual deve ser de pelo menos 1 unidade.")
        @Max(value = 20, message = "A quantidade atual deve ser de no maximo 20 unidades.")
        Integer currentQuantity,

        @Schema(description = "IDs opcionais de outros alimentos ja presentes na cesta para nao repetir na sugestao")
        @Size(max = 200, message = "A lista de alimentos excluidos suporta no maximo 200 itens.")
        List<@NotNull(message = "ID de alimento excluido nao pode ser nulo.") @Positive(message = "ID de alimento excluido deve ser positivo.") Long> excludeFoodIds,

        @Schema(description = "Tags de restricao alimentar e nutricional ativas")
        List<String> excludedTags,

        @Schema(description = "Mapa opcional de Precos Personalizados pontuais (foodId -> preco em R$)")
        Map<Long, BigDecimal> customPricesBrl,

        @Schema(description = "Itens opcionais na Despensa para respeitar o teto semanal em gramas")
        @Size(max = 200, message = "A despensa suporta no maximo 200 itens.")
        List<@Valid @NotNull(message = "Item da despensa nao pode ser nulo.") PantryItemRequest> pantryItems,

        @Schema(description = "Limite opcional de alternativas retornadas (quando omitido, retorna todas as alternativas compativeis)", example = "10")
        @Min(value = 1, message = "O limite deve ser de pelo menos 1 alternativa.")
        @Max(value = 50, message = "O limite deve ser de no maximo 50 alternativas.")
        Integer limit
) {
}
