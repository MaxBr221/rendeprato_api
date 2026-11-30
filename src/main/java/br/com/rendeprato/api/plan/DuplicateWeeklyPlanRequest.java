package br.com.rendeprato.api.plan;

import jakarta.validation.constraints.Size;

/**
 * Payload opcional ao duplicar um Plano Semanal anterior.
 */
public record DuplicateWeeklyPlanRequest(
        @Size(max = 120, message = "O titulo deve ter no maximo 120 caracteres.")
        String title
) {
}
