package br.com.rendeprato.api.recipe;

import br.com.rendeprato.api.common.ServiceUnavailableException;
import br.com.rendeprato.api.config.GeminiProperties;
import br.com.rendeprato.api.recipe.GeneratedRecipeDraft.GeneratedSection;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.genai.Client;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.GenerateContentResponse;
import com.google.genai.types.Schema;
import com.google.genai.types.Type;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Adaptador oficial com a Google Gemini API (Structured Output JSON) para combinacao culinaria.
 */
@Component
public class GoogleGenAiRecipeClient implements RecipeGeneratorClient {

    private static final Logger log = LoggerFactory.getLogger(GoogleGenAiRecipeClient.class);
    private static final String DEFAULT_MODEL = "gemini-3.8-flash";

    private static final Schema RECIPE_SCHEMA = buildRecipeSchema();

    private final GeminiProperties geminiProperties;
    private final ObjectMapper objectMapper;

    public GoogleGenAiRecipeClient(GeminiProperties geminiProperties, ObjectMapper objectMapper) {
        this.geminiProperties = geminiProperties;
        this.objectMapper = objectMapper;
    }

    private static Schema buildRecipeSchema() {
        Schema ingredientSchema = Schema.builder()
                .type(Type.Known.OBJECT)
                .properties(Map.of(
                        "foodId", Schema.builder().type(Type.Known.INTEGER).build(),
                        "portionNote", Schema.builder().type(Type.Known.STRING).build()))
                .required("foodId", "portionNote")
                .build();

        Schema sectionSchema = Schema.builder()
                .type(Type.Known.OBJECT)
                .properties(Map.of(
                        "title", Schema.builder().type(Type.Known.STRING).build(),
                        "scheduleLabel", Schema.builder().type(Type.Known.STRING).build(),
                        "prepMinutes", Schema.builder().type(Type.Known.INTEGER).build(),
                        "ingredients", Schema.builder().type(Type.Known.ARRAY).items(ingredientSchema).build(),
                        "steps", Schema.builder().type(Type.Known.ARRAY)
                                .items(Schema.builder().type(Type.Known.STRING).build())
                                .build()))
                .required("title", "scheduleLabel", "prepMinutes", "ingredients", "steps")
                .build();

        return Schema.builder()
                .type(Type.Known.OBJECT)
                .properties(Map.of(
                        "title", Schema.builder().type(Type.Known.STRING).build(),
                        "summary", Schema.builder().type(Type.Known.STRING).build(),
                        "storageTip", Schema.builder().type(Type.Known.STRING).build(),
                        "sections", Schema.builder().type(Type.Known.ARRAY).items(sectionSchema).build()))
                .required("title", "summary", "storageTip", "sections")
                .build();
    }

    @Override
    public GeneratedRecipeDraft generate(RecipeGenerationCommand command) {
        if (!geminiProperties.isConfigured()) {
            throw new ServiceUnavailableException(
                    "Integracao Gemini indisponivel: configure GEMINI_API_KEY para gerar roteiros culinarios.");
        }

        String modelName = (geminiProperties.model() == null || geminiProperties.model().isBlank())
                ? DEFAULT_MODEL
                : geminiProperties.model().trim();

        String prompt = buildPrompt(command);
        try (Client client = Client.builder().apiKey(geminiProperties.apiKey().trim()).build()) {
            GenerateContentConfig config = GenerateContentConfig.builder()
                    .responseMimeType("application/json")
                    .candidateCount(1)
                    .responseSchema(RECIPE_SCHEMA)
                    .build();

            GenerateContentResponse response = client.models.generateContent(modelName, prompt, config);
            String jsonText = response.text();
            if (jsonText == null || jsonText.isBlank()) {
                throw new ServiceUnavailableException("Gemini retornou resposta vazia para o roteiro culinario.");
            }

            GeminiRecipeJson parsed = objectMapper.readValue(jsonText, GeminiRecipeJson.class);
            return new GeneratedRecipeDraft(
                    parsed.title(),
                    parsed.summary(),
                    parsed.storageTip(),
                    parsed.sections(),
                    modelName);
        } catch (ServiceUnavailableException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Falha ao gerar roteiro culinario via Gemini (modelo={}): {}", modelName, ex.getMessage(), ex);
            throw new ServiceUnavailableException(
                    "Nao foi possivel gerar o roteiro culinario via Gemini no momento.", ex);
        }
    }

    private String buildPrompt(RecipeGenerationCommand command) {
        String modeInstruction = command.mode() == RecipeMode.MARMITAS_LOTE
                ? "Organize como um roteiro pratico de preparo em lote / marmitas da semana (2 a 4 blocos eficientes de cozinha)."
                : "Organize como um cardapio realista de 7 dias (Segunda a Domingo) distribuindo as refeicoes principais.";

        String foodsList = command.allowedFoods().stream()
                .map(f -> "- foodId=" + f.foodId() + " | nome=" + f.name()
                        + " | categoria=" + f.category()
                        + " | totalDisponivel=" + f.totalGrams() + "g (" + f.unitLabel() + ")")
                .collect(Collectors.joining("\n"));

        String restrictions = (command.excludedTags() == null || command.excludedTags().isEmpty())
                ? "nenhuma"
                : String.join(", ", command.excludedTags());

        return """
                Voce e um assistente de organizacao culinaria brasileira para o app RendePrato.
                %s

                Regras obrigatorias:
                1. Use ESTRITAMENTE os foodId listados abaixo. NUNCA invente ingredientes externos nem outros foodId.
                2. NUNCA informe precos em R$ nem calorias ou macros numericos inventados.
                3. Informe portionNote pratico em linguagem caseira (ex.: "500g em cubos", "2 ovos") coerente com o total disponivel.
                4. Respeite as restricoes ativas (%s) e o objetivo (%s) do plano "%s".
                5. Responda apenas em portugues do Brasil no JSON estruturado solicitado.

                Alimentos permitidos no Plano Semanal:
                %s
                """.formatted(
                modeInstruction,
                restrictions,
                command.goal(),
                command.planTitle(),
                foodsList);
    }

    private record GeminiRecipeJson(
            String title,
            String summary,
            String storageTip,
            List<GeneratedSection> sections
    ) {
    }
}
