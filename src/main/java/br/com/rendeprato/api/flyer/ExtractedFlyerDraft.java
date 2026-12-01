package br.com.rendeprato.api.flyer;

import java.math.BigDecimal;
import java.util.List;

/**
 * Saida bruta retornada pela camada de IA antes da validacao e matching deterministico no catalogo.
 */
public record ExtractedFlyerDraft(
        List<ExtractedFlyerLine> items,
        String modelName
) {
    public record ExtractedFlyerLine(
            String productName,
            BigDecimal priceBrl,
            String unitLabel,
            Long suggestedFoodId
    ) {
    }
}
