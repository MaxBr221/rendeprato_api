package br.com.rendeprato.api.billing;

/**
 * Estado de um Checkout de Assinatura emitido no gateway.
 */
public enum CheckoutStatus {
    PENDING,
    CONFIRMED,
    FAILED,
    CANCELED,
    REFUNDED
}
