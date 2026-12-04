package br.com.rendeprato.api.billing;

import java.math.BigDecimal;

/**
 * Porta desacoplada para provedores de pagamento PIX e Cartao (Asaas, Mercado Pago, etc.).
 */
public interface PaymentGatewayClient {

    GatewayCheckoutResult createSubscriptionCheckout(CreateCheckoutCommand command);

    record CreateCheckoutCommand(
            Long userId,
            String customerName,
            String customerEmail,
            String cpfCnpj,
            BillingCycle billingCycle,
            PaymentMethod paymentMethod,
            BigDecimal amountBrl
    ) {
    }

    record GatewayCheckoutResult(
            String provider,
            String externalSubscriptionId,
            String externalPaymentId,
            String checkoutUrl,
            String pixCopyPaste,
            String pixQrCodeBase64
    ) {
    }
}
