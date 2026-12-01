package br.com.rendeprato.api.planner;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record PlanSimulationRequest(
        @Schema(description = "Orcamento semanal maximo em Reais (R$)", example = "130.00")
        @NotNull(message = "Informe o orcamento semanal em Reais")
        @DecimalMin(value = "30.00", message = "O orcamento semanal minimo para simulacao e R$ 30,00")
        @DecimalMax(value = "5000.00", message = "O orcamento semanal maximo suportado e R$ 5000,00")
        @Digits(integer = 4, fraction = 2, message = "O orcamento semanal deve ter no maximo 2 casas decimais")
        BigDecimal weeklyBudgetBrl,

        @Schema(description = "Objetivo principal do planejamento", example = "HIPERTROFIA")
        @NotNull(message = "Informe o objetivo do planejamento")
        GoalType goal,

        @Schema(description = "Meta diaria opcional de proteinas em gramas", example = "120")
        @Min(value = 30, message = "Meta proteica minima e 30g/dia")
        @Max(value = 350, message = "Meta proteica maxima e 350g/dia")
        Integer dailyProteinTargetGrams,

        @Schema(description = "Tags de restricao para excluir alimentos (ex: lactose, gluten, carne, ovo, peixe, amendoim, leite, alto_sodio, alto_indice_glicemico, acucar_adicionado)")
        List<String> excludedTags,

        @Schema(description = "Mapa opcional de preco customizado por ID do alimento (foodId -> preco em R$)")
        Map<Long, BigDecimal> customPricesBrl,

        @Schema(description = "Lista opcional de itens ja disponiveis na Despensa em gramas (quando omitida por usuario autenticado, usa a despensa salva)")
        @Size(max = 200, message = "A despensa suporta no maximo 200 itens por simulacao")
        List<@Valid @NotNull(message = "Item da despensa nao pode ser nulo") PantryItemRequest> pantryItems,

        @Schema(description = "IDs opcionais de alimentos em promocao (ex: extraidos de encarte) para priorizar na selecao dentro do orcamento")
        @Size(max = 200, message = "A lista de promocoes suporta no maximo 200 itens por simulacao")
        List<@NotNull(message = "ID promocional nao pode ser nulo") Long> promotionalFoodIds,

        @Schema(description = "Quantidade de pessoas na casa (1 a 10, padrao 1)", example = "2")
        @Min(value = 1, message = "A quantidade de pessoas na casa deve ser no minimo 1")
        @Max(value = 10, message = "A quantidade de pessoas na casa suporta no maximo 10 moradores")
        Integer householdSize,

        @Schema(description = "Perfis individuais opcionais dos moradores para somar metas e unir restricoes")
        @Size(max = 10, message = "A simulacao suporta no maximo 10 perfis familiares")
        List<@Valid @NotNull(message = "Perfil familiar nao pode ser nulo") HouseholdMemberProfileRequest> householdProfiles
) {

    public PlanSimulationRequest(
            BigDecimal weeklyBudgetBrl,
            GoalType goal,
            Integer dailyProteinTargetGrams,
            List<String> excludedTags,
            Map<Long, BigDecimal> customPricesBrl
    ) {
        this(weeklyBudgetBrl, goal, dailyProteinTargetGrams, excludedTags, customPricesBrl, null, null, null, null);
    }

    public PlanSimulationRequest(
            BigDecimal weeklyBudgetBrl,
            GoalType goal,
            Integer dailyProteinTargetGrams,
            List<String> excludedTags,
            Map<Long, BigDecimal> customPricesBrl,
            List<PantryItemRequest> pantryItems
    ) {
        this(weeklyBudgetBrl, goal, dailyProteinTargetGrams, excludedTags, customPricesBrl, pantryItems, null, null, null);
    }

    public PlanSimulationRequest(
            BigDecimal weeklyBudgetBrl,
            GoalType goal,
            Integer dailyProteinTargetGrams,
            List<String> excludedTags,
            Map<Long, BigDecimal> customPricesBrl,
            List<PantryItemRequest> pantryItems,
            List<Long> promotionalFoodIds
    ) {
        this(weeklyBudgetBrl, goal, dailyProteinTargetGrams, excludedTags, customPricesBrl, pantryItems, promotionalFoodIds, null, null);
    }
}
