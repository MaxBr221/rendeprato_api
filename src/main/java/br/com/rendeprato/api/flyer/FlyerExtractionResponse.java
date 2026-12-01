package br.com.rendeprato.api.flyer;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Resposta estruturada da leitura de encarte, pronta para revisao e aplicacao na simulacao semanal.
 */
public record FlyerExtractionResponse(
        String modelName,
        List<FlyerExtractedItemResponse> items,
        Map<Long, BigDecimal> suggestedCustomPricesBrl,
        List<Long> suggestedPromotionalFoodIds,
        List<String> notes
) {
}
