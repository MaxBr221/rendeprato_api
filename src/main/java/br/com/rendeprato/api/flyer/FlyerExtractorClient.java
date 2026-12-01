package br.com.rendeprato.api.flyer;

/**
 * Porta para extracao multimodal de ofertas em imagens de Encarte Promocional.
 */
public interface FlyerExtractorClient {

    ExtractedFlyerDraft extract(FlyerExtractionCommand command);
}
