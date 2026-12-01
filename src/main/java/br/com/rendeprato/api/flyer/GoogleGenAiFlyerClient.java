package br.com.rendeprato.api.flyer;

import br.com.rendeprato.api.common.ServiceUnavailableException;
import br.com.rendeprato.api.config.GeminiProperties;
import br.com.rendeprato.api.flyer.ExtractedFlyerDraft.ExtractedFlyerLine;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.genai.Client;
import com.google.genai.types.Content;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.GenerateContentResponse;
import com.google.genai.types.Part;
import com.google.genai.types.Schema;
import com.google.genai.types.Type;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Adaptador multimodal com a Google Gemini API para extrair ofertas de encartes em JSON estruturado.
 */
@Component
public class GoogleGenAiFlyerClient implements FlyerExtractorClient {

    private static final Logger log = LoggerFactory.getLogger(GoogleGenAiFlyerClient.class);
    private static final String DEFAULT_MODEL = "gemini-3.8-flash";
    private static final Schema FLYER_SCHEMA = buildFlyerSchema();

    private final GeminiProperties geminiProperties;
    private final ObjectMapper objectMapper;

    public GoogleGenAiFlyerClient(GeminiProperties geminiProperties, ObjectMapper objectMapper) {
        this.geminiProperties = geminiProperties;
        this.objectMapper = objectMapper;
    }

    private static Schema buildFlyerSchema() {
        Schema itemSchema = Schema.builder()
                .type(Type.Known.OBJECT)
                .properties(Map.of(
                        "productName", Schema.builder().type(Type.Known.STRING).build(),
                        "priceBrl", Schema.builder().type(Type.Known.NUMBER).build(),
                        "unitLabel", Schema.builder().type(Type.Known.STRING).build(),
                        "suggestedFoodId", Schema.builder().type(Type.Known.INTEGER).nullable(true).build()))
                .required("productName", "priceBrl", "unitLabel")
                .build();

        return Schema.builder()
                .type(Type.Known.OBJECT)
                .properties(Map.of(
                        "items", Schema.builder().type(Type.Known.ARRAY).items(itemSchema).build()))
                .required("items")
                .build();
    }

    @Override
    public ExtractedFlyerDraft extract(FlyerExtractionCommand command) {
        if (!geminiProperties.isConfigured()) {
            throw new ServiceUnavailableException(
                    "Integracao Gemini indisponivel: configure GEMINI_API_KEY para ler encartes.");
        }

        String modelName = (geminiProperties.model() == null || geminiProperties.model().isBlank())
                ? DEFAULT_MODEL
                : geminiProperties.model().trim();

        String prompt = buildPrompt(command);
        try (Client client = Client.builder().apiKey(geminiProperties.apiKey().trim()).build()) {
            Content content = Content.fromParts(
                    Part.fromText(prompt),
                    Part.fromBytes(command.imageBytes(), command.mimeType()));

            GenerateContentConfig config = GenerateContentConfig.builder()
                    .responseMimeType("application/json")
                    .candidateCount(1)
                    .responseSchema(FLYER_SCHEMA)
                    .build();

            GenerateContentResponse response = client.models.generateContent(modelName, content, config);
            String jsonText = response.text();
            if (jsonText == null || jsonText.isBlank()) {
                throw new ServiceUnavailableException("Gemini retornou resposta vazia ao ler o encarte.");
            }

            GeminiFlyerJson parsed = objectMapper.readValue(jsonText, GeminiFlyerJson.class);
            List<ExtractedFlyerLine> lines = parsed.items() == null
                    ? List.of()
                    : parsed.items().stream()
                            .map(item -> new ExtractedFlyerLine(
                                    item.productName(),
                                    item.priceBrl(),
                                    item.unitLabel(),
                                    item.suggestedFoodId()))
                            .toList();
            return new ExtractedFlyerDraft(lines, modelName);
        } catch (ServiceUnavailableException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Falha ao extrair encarte via Gemini (modelo={}): {}", modelName, ex.getMessage(), ex);
            throw new ServiceUnavailableException(
                    "Nao foi possivel extrair ofertas do encarte via Gemini no momento.", ex);
        }
    }

    private String buildPrompt(FlyerExtractionCommand command) {
        String catalogHints = command.catalogHints().stream()
                .map(h -> "- foodId=" + h.foodId() + " | nome=" + h.name() + " | unidade=" + h.unitLabel())
                .collect(Collectors.joining("\n"));

        return """
                Voce e um leitor preciso de encartes de supermercado brasileiros.
                Analise a imagem do encarte e extraia apenas os produtos alimenticios claramente legiveis com seu preco promocional em Reais (R$) e unidade comercial (ex: "1 kg", "duzia", "pacote 500g", "unidade").

                Regras obrigatorias:
                1. Nao invente produtos ou precos ilegiveis.
                2. Informe priceBrl como numero decimal positivo (ex: 16.90).
                3. Quando o produto corresponder claramente a um item do catalogo abaixo, preencha suggestedFoodId com o foodId exato; caso contrario, deixe null.

                Catalogo disponivel:
                %s
                """.formatted(catalogHints);
    }

    private record GeminiFlyerJson(List<GeminiFlyerItemJson> items) {
    }

    private record GeminiFlyerItemJson(
            String productName,
            BigDecimal priceBrl,
            String unitLabel,
            Long suggestedFoodId
    ) {
    }
}
