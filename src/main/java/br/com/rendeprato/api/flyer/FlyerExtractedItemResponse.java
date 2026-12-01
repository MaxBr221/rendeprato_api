package br.com.rendeprato.api.flyer;

import java.math.BigDecimal;

/**
 * Item extraido do encarte com sugestao de vinculo ao catalogo e nivel de confianca para revisao.
 */
public record FlyerExtractedItemResponse(
        String extractedProduct,
        BigDecimal extractedPriceBrl,
        String extractedUnit,
        Long suggestedFoodId,
        String suggestedFoodName,
        String catalogUnitLabel,
        FlyerMatchConfidence confidence
) {
}
