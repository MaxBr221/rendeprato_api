package br.com.rendeprato.api.billing;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * Payload opcional para ativar ou renovar assinatura PRO (preparacao para gateway BACK-015).
 */
public record ActivateProRequest(
        @Schema(description = "Duracao do ciclo em dias (padrao 30)", example = "30")
        @Min(value = 1, message = "Duracao minima do ciclo e 1 dia")
        @Max(value = 366, message = "Duracao maxima do ciclo e 366 dias")
        Integer cycleDays
) {
}
