package br.com.rendeprato.api.flyer;

import java.util.List;

/**
 * Comando imutavel enviado ao cliente multimodal para extrair ofertas de um Encarte Promocional.
 */
public record FlyerExtractionCommand(
        byte[] imageBytes,
        String mimeType,
        List<CatalogHint> catalogHints
) {
    public record CatalogHint(
            Long foodId,
            String name,
            String unitLabel
    ) {
    }
}
