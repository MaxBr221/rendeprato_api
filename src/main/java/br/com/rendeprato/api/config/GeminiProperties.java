package br.com.rendeprato.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriedades de integracao com a Google Gemini API (leitura de encartes e combinacao de receitas).
 */
@ConfigurationProperties(prefix = "rendeprato.gemini")
public record GeminiProperties(
        String apiKey,
        String model
) {
    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }
}
