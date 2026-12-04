package br.com.rendeprato.api.billing;

/**
 * Confirmacao padronizada do processamento idempotente de webhook de pagamento.
 */
public record WebhookAckResponse(
        String provider,
        String eventId,
        String eventType,
        boolean alreadyProcessed,
        String outcome
) {
}
