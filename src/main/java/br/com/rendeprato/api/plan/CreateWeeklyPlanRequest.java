package br.com.rendeprato.api.plan;

import br.com.rendeprato.api.planner.GoalType;
import br.com.rendeprato.api.planner.PantryItemRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/**
 * Payload para salvar uma Cesta Semanal como Plano Semanal do usuario autenticado.
 */
public record CreateWeeklyPlanRequest(
        @Schema(description = "Titulo opcional do Plano Semanal", example = "Semana 01/12")
        @Size(max = 120, message = "O titulo deve ter no maximo 120 caracteres.")
        String title,

        @Schema(description = "Objetivo nutricional do plano", example = "HIPERTROFIA")
        @NotNull(message = "Informe o objetivo do plano.")
        GoalType goal,

        @Schema(description = "Orcamento semanal planejado em Reais (R$)", example = "130.00")
        @NotNull(message = "Informe o orcamento semanal em Reais.")
        @DecimalMin(value = "30.00", message = "O orcamento semanal minimo e R$ 30,00.")
        @DecimalMax(value = "5000.00", message = "O orcamento semanal maximo e R$ 5000,00.")
        @Digits(integer = 4, fraction = 2, message = "O orcamento semanal deve ter no maximo 2 casas decimais.")
        BigDecimal weeklyBudgetBrl,

        @Schema(description = "Meta diaria opcional de proteina em gramas", example = "120")
        @Min(value = 30, message = "Meta proteica minima e 30g/dia.")
        @Max(value = 350, message = "Meta proteica maxima e 350g/dia.")
        Integer targetDailyProteinGrams,

        @Schema(description = "Tags de restricao alimentar aplicadas ao plano")
        @Size(max = 20, message = "Informe no maximo 20 tags excluidas.")
        Set<@Size(max = 24, message = "Cada tag excluida deve ter no maximo 24 caracteres.") String> excludedTags,

        @Schema(description = "Itens da lista de compras do Plano Semanal")
        @NotEmpty(message = "Informe ao menos um item de compra no plano.")
        @Size(max = 200, message = "O plano suporta no maximo 200 itens.")
        List<@Valid @NotNull(message = "Item do plano nao pode ser nulo.") CreatePlanItemRequest> items,

        @Schema(description = "Itens opcionais da Despensa aproveitados nesta semana")
        @Size(max = 200, message = "A despensa do plano suporta no maximo 200 itens.")
        List<@Valid @NotNull(message = "Item da despensa nao pode ser nulo.") PantryItemRequest> pantryItems
) {
}
