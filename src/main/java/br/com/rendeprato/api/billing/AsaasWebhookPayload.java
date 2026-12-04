package br.com.rendeprato.api.billing;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Payload de Evento de Webhook emitido pelo gateway Asaas.
 */
public record AsaasWebhookPayload(
        @NotBlank(message = "id do evento obrigatorio")
        @Size(max = 120, message = "id do evento excede 120 caracteres")
        String id,
        @NotBlank(message = "tipo do evento obrigatorio")
        @Size(max = 64, message = "tipo do evento excede 64 caracteres")
        String event,
        @Valid
        WebhookPaymentData payment,
        @Valid
        WebhookSubscriptionData subscription
) {
    public record WebhookPaymentData(
            @Size(max = 120, message = "id do pagamento excede 120 caracteres")
            String id,
            @Size(max = 120, message = "id da assinatura excede 120 caracteres")
            String subscription,
            @Size(max = 64, message = "externalReference excede 64 caracteres")
            String externalReference,
            BigDecimal value,
            @Size(max = 32, message = "status do pagamento excede 32 caracteres")
            String status
    ) {
    }

    public record WebhookSubscriptionData(
            @Size(max = 120, message = "id da assinatura excede 120 caracteres")
            String id,
            @Size(max = 64, message = "externalReference excede 64 caracteres")
            String externalReference,
            @Size(max = 32, message = "status da assinatura excede 32 caracteres")
            String status
    ) {
    }
}
