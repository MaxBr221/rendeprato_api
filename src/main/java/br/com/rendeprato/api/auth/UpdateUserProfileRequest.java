package br.com.rendeprato.api.auth;

import br.com.rendeprato.api.planner.GoalType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.Set;

/**
 * Payload de atualizacao do perfil e preferencias nutricionais do usuario autenticado.
 */
public record UpdateUserProfileRequest(
        @NotBlank(message = "Informe o nome.")
        @Size(max = 120, message = "O nome deve ter no maximo 120 caracteres.")
        String name,

        @DecimalMin(value = "30.00", message = "O orcamento semanal padrao deve ser de pelo menos R$ 30,00.")
        @DecimalMax(value = "5000.00", message = "O orcamento semanal padrao deve ser de no maximo R$ 5000,00.")
        BigDecimal defaultWeeklyBudgetBrl,

        GoalType defaultGoal,

        @Min(value = 30, message = "A meta diaria de proteina deve ser de pelo menos 30 g.")
        @Max(value = 350, message = "A meta diaria de proteina deve ser de no maximo 350 g.")
        Integer defaultDailyProteinTargetGrams,

        @Size(max = 20, message = "Informe no maximo 20 tags excluidas.")
        Set<@Size(max = 24, message = "Cada tag excluida deve ter no maximo 24 caracteres.") String> defaultExcludedTags
) {
}
