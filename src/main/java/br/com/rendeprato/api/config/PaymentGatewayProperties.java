package br.com.rendeprato.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuracoes de integracao com o gateway de pagamentos (Asaas ou equivalente desacoplado).
 */
@ConfigurationProperties(prefix = "rendeprato.billing.gateway")
public record PaymentGatewayProperties(
        String provider,
        String baseUrl,
        String apiKey,
        String webhookToken,
        int timeoutSeconds
) {
    public PaymentGatewayProperties {
        if (provider == null || provider.isBlank()) {
            provider = "ASAAS";
        }
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "https://api-sandbox.asaas.com/v3";
        } else {
            baseUrl = baseUrl.trim().replaceAll("/+$", "");
        }
        if (timeoutSeconds <= 0) {
            timeoutSeconds = 10;
        }
    }

    public boolean isApiKeyConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    public boolean isWebhookTokenConfigured() {
        return webhookToken != null && !webhookToken.isBlank();
    }
}
