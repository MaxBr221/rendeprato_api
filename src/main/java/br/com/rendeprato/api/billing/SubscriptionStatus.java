package br.com.rendeprato.api.billing;

/**
 * Estado operacional da Assinatura (incluindo inadimplencia com carencia).
 */
public enum SubscriptionStatus {
    ACTIVE,
    PAST_DUE,
    CANCELED
}
