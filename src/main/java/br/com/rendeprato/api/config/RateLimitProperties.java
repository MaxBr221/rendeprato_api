package br.com.rendeprato.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuracoes de Rate Limiting para rotas publicas e endpoints consumidores da Gemini API.
 */
@ConfigurationProperties(prefix = "rendeprato.rate-limit")
public record RateLimitProperties(
        boolean enabled,
        int windowSeconds,
        int publicMaxRequests,
        int aiMaxRequests,
        int maxBuckets
) {
    public RateLimitProperties {
        if (windowSeconds <= 0) {
            windowSeconds = 60;
        }
        if (publicMaxRequests <= 0) {
            publicMaxRequests = 30;
        }
        if (aiMaxRequests <= 0) {
            aiMaxRequests = 10;
        }
        if (maxBuckets <= 0) {
            maxBuckets = 10_000;
        }
    }
}
