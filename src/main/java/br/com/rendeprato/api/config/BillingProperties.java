package br.com.rendeprato.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuracoes de cotas mensais do plano FREE e periodo de carencia PRO.
 */
@ConfigurationProperties(prefix = "rendeprato.billing")
public record BillingProperties(
        int freeRecipesPerMonth,
        int freeFlyerExtractionsPerMonth,
        int freeSavedPlansPerMonth,
        int proGracePeriodDays,
        boolean allowSelfServiceProActivation
) {
    public BillingProperties {
        if (freeRecipesPerMonth < 0) {
            freeRecipesPerMonth = 2;
        }
        if (freeFlyerExtractionsPerMonth < 0) {
            freeFlyerExtractionsPerMonth = 2;
        }
        if (freeSavedPlansPerMonth < 0) {
            freeSavedPlansPerMonth = 5;
        }
        if (proGracePeriodDays < 0) {
            proGracePeriodDays = 3;
        }
    }
}
