package br.com.rendeprato.api.planner;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Perfil individual opcional de um morador dentro de uma simulacao familiar.
 */
public record HouseholdMemberProfileRequest(
        @Schema(description = "Identificacao opcional do morador (ex: Adulto 1, Filho)", example = "Adulto 1")
        @Size(max = 60, message = "O rotulo do perfil deve ter no maximo 60 caracteres")
        String label,

        @Schema(description = "Objetivo opcional do morador (padrao: objetivo principal da simulacao)", example = "HIPERTROFIA")
        GoalType goal,

        @Schema(description = "Meta diaria opcional de proteina do morador em gramas", example = "120")
        @Min(value = 30, message = "Meta proteica minima do morador e 30g/dia")
        @Max(value = 350, message = "Meta proteica maxima do morador e 350g/dia")
        Integer dailyProteinTargetGrams,

        @Schema(description = "Restricoes alimentares especificas deste morador")
        @Size(max = 30, message = "Cada perfil suporta no maximo 30 restricoes alimentares")
        List<String> excludedTags
) {
}
