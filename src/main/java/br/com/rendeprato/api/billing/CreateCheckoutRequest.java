package br.com.rendeprato.api.billing;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Requisicao para iniciar Checkout de Assinatura PRO (PIX ou Cartao).
 */
public record CreateCheckoutRequest(
        @Schema(description = "Ciclo da assinatura B2C (MONTHLY = R$ 19,90 ou ANNUAL = R$ 149,00)", example = "MONTHLY")
        @NotNull(message = "Informe o ciclo da assinatura (MONTHLY ou ANNUAL)")
        BillingCycle billingCycle,

        @Schema(description = "Metodo de pagamento (PIX ou CREDIT_CARD)", example = "PIX")
        @NotNull(message = "Informe o metodo de pagamento (PIX ou CREDIT_CARD)")
        PaymentMethod paymentMethod,

        @Schema(description = "CPF/CNPJ opcional do pagador (11 ou 14 digitos numericos, exigido por alguns gateways)", nullable = true)
        @Pattern(regexp = "^$|(\\d{11}|\\d{14})$", message = "CPF/CNPJ deve conter 11 ou 14 digitos numericos")
        String cpfCnpj
) {
}
