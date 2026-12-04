package br.com.rendeprato.api.billing;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Dados do checkout gerado no gateway de pagamentos (URL, QR Code PIX e valor autoritativo).
 */
public record CheckoutResponse(
        Long checkoutId,
        String provider,
        @Schema(nullable = true)
        String externalSubscriptionId,
        String externalPaymentId,
        BillingCycle billingCycle,
        PaymentMethod paymentMethod,
        BigDecimal amountBrl,
        CheckoutStatus status,
        @Schema(nullable = true)
        String checkoutUrl,
        @Schema(nullable = true)
        String pixCopyPaste,
        @Schema(nullable = true)
        String pixQrCodeBase64,
        OffsetDateTime createdAt
) {
}
