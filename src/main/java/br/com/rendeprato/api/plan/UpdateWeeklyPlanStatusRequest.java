package br.com.rendeprato.api.plan;

import jakarta.validation.constraints.NotNull;

/**
 * Atualizacao de status do Plano Semanal (concluir compra ou reabrir semana).
 */
public record UpdateWeeklyPlanStatusRequest(
        @NotNull(message = "Informe o novo status do plano semanal.")
        WeeklyPlanStatus status
) {
}
