package br.com.rendeprato.api.billing;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/billing/webhooks")
@Tag(name = "Billing Webhooks", description = "Recepcao assinada e idempotente de eventos de pagamento")
public class PaymentWebhookController {

    private final PaymentWebhookService paymentWebhookService;

    public PaymentWebhookController(PaymentWebhookService paymentWebhookService) {
        this.paymentWebhookService = paymentWebhookService;
    }

    @PostMapping("/asaas")
    @Operation(summary = "Recebe Evento de Webhook do Asaas com validacao do header asaas-access-token e idempotencia")
    public WebhookAckResponse handleAsaasWebhook(
            @RequestHeader(value = "asaas-access-token", required = false) String accessToken,
            @RequestBody AsaasWebhookPayload payload
    ) {
        return paymentWebhookService.processAsaasWebhook(accessToken, payload);
    }
}
