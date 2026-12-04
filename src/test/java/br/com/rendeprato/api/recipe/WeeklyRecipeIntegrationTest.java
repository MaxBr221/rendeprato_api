package br.com.rendeprato.api.recipe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.rendeprato.api.common.ServiceUnavailableException;
import br.com.rendeprato.api.recipe.GeneratedRecipeDraft.GeneratedIngredient;
import br.com.rendeprato.api.recipe.GeneratedRecipeDraft.GeneratedSection;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "rendeprato.billing.free-recipes-per-month=10")
class WeeklyRecipeIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private RecipeGeneratorClient recipeGeneratorClient;

    @Test
    void shouldRequireAuthGenerateCacheForceRegenerateIsolateAndHandleFailures() throws Exception {
        mockMvc.perform(post("/api/v1/plans/1/recipe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Nao autenticado"));

        String tokenUserA = registerAndGetAccessToken("Olivia Receita", "olivia.receita@example.com");
        String tokenUserB = registerAndGetAccessToken("Paulo Intruso", "paulo.intruso@example.com");

        JsonNode catalog = fetchCatalog();
        long firstFoodId = catalog.get(0).get("id").asLong();
        String firstFoodName = catalog.get(0).get("name").asText();
        long secondFoodId = catalog.get(1).get("id").asLong();

        long planId = createPlan(tokenUserA, firstFoodId, secondFoodId);

        // GET antes de gerar retorna 404
        mockMvc.perform(get("/api/v1/plans/" + planId + "/recipe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        GeneratedRecipeDraft batchDraft = new GeneratedRecipeDraft(
                "Roteiro de Marmitas em Lote",
                "Organizacao pratica em 2 blocos.",
                "Conservar refrigerado por ate 4 dias.",
                List.of(new GeneratedSection(
                        "Preparo Base",
                        "Domingo (50 min)",
                        50,
                        List.of(
                                new GeneratedIngredient(firstFoodId, "porcao principal"),
                                new GeneratedIngredient(secondFoodId, "acompanhamento da despensa")),
                        List.of("Prepare o item principal.", "Porcione em 5 marmitas."))),
                "gemini-3.8-flash");

        when(recipeGeneratorClient.generate(any(RecipeGenerationCommand.class))).thenReturn(batchDraft);

        // 1. Primeira geracao (MARMITAS_LOTE padrao) -> cached: false
        mockMvc.perform(post("/api/v1/plans/" + planId + "/recipe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planId").value(planId))
                .andExpect(jsonPath("$.mode").value("MARMITAS_LOTE"))
                .andExpect(jsonPath("$.cached").value(false))
                .andExpect(jsonPath("$.sections[0].ingredients[0].foodName").value(firstFoodName));

        // 2. Segunda chamada sem forceRegenerate retorna cache (cached: true) sem chamar Gemini de novo
        mockMvc.perform(post("/api/v1/plans/" + planId + "/recipe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"MARMITAS_LOTE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cached").value(true))
                .andExpect(jsonPath("$.title").value("Roteiro de Marmitas em Lote"));

        mockMvc.perform(get("/api/v1/plans/" + planId + "/recipe?mode=MARMITAS_LOTE")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cached").value(true));

        verify(recipeGeneratorClient, times(1)).generate(any(RecipeGenerationCommand.class));

        // 3. Geracao no modo CARDAPIO_7_DIAS com forceRegenerate
        GeneratedRecipeDraft sevenDayDraft = new GeneratedRecipeDraft(
                "Cardapio 7 Dias",
                "Refeicoes da semana.",
                "Armazenar em potes fechados.",
                List.of(new GeneratedSection(
                        "Segunda-feira",
                        "Almoco",
                        25,
                        List.of(new GeneratedIngredient(firstFoodId, "150g")),
                        List.of("Grelhar e servir."))),
                "gemini-3.8-flash");
        when(recipeGeneratorClient.generate(any(RecipeGenerationCommand.class))).thenReturn(sevenDayDraft);

        mockMvc.perform(post("/api/v1/plans/" + planId + "/recipe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"CARDAPIO_7_DIAS\",\"forceRegenerate\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("CARDAPIO_7_DIAS"))
                .andExpect(jsonPath("$.cached").value(false))
                .andExpect(jsonPath("$.title").value("Cardapio 7 Dias"));

        // 4. Isolamento anti-IDOR para Usuario B (404)
        mockMvc.perform(get("/api/v1/plans/" + planId + "/recipe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserB))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/plans/" + planId + "/recipe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());

        // 5. Falha do Gemini ou ingrediente alucinado retorna 503 ProblemDetail
        when(recipeGeneratorClient.generate(any(RecipeGenerationCommand.class)))
                .thenThrow(new ServiceUnavailableException("Gemini indisponivel"));

        mockMvc.perform(post("/api/v1/plans/" + planId + "/recipe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"CARDAPIO_7_DIAS\",\"forceRegenerate\":true}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.title").value("Servico temporariamente indisponivel"));

        GeneratedRecipeDraft hallucinated = new GeneratedRecipeDraft(
                "Invalido", "Resumo", "Dica",
                List.of(new GeneratedSection("Dia 1", "Almoco", 15,
                        List.of(new GeneratedIngredient(999999L, "ingrediente inventado")),
                        List.of("Preparar."))),
                "gemini-3.8-flash");
        when(recipeGeneratorClient.generate(any(RecipeGenerationCommand.class))).thenReturn(hallucinated);

        mockMvc.perform(post("/api/v1/plans/" + planId + "/recipe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"CARDAPIO_7_DIAS\",\"forceRegenerate\":true}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503));

        // Cache anterior de CARDAPIO_7_DIAS permanece intacto apos falha
        String stillCached = mockMvc.perform(get("/api/v1/plans/" + planId + "/recipe?mode=CARDAPIO_7_DIAS")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        assertThat(objectMapper.readTree(stillCached).get("title").asText()).isEqualTo("Cardapio 7 Dias");
    }

    private long createPlan(String token, long firstFoodId, long secondFoodId) throws Exception {
        String payload = """
                {
                  "title": "Plano Receita",
                  "goal": "HIPERTROFIA",
                  "weeklyBudgetBrl": 120.00,
                  "items": [
                    { "foodId": %d, "quantity": 1 }
                  ],
                  "pantryItems": [
                    { "foodId": %d, "availableGrams": 400 }
                  ]
                }
                """.formatted(firstFoodId, secondFoodId);

        String response = mockMvc.perform(post("/api/v1/plans")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        return objectMapper.readTree(response).get("id").asLong();
    }

    private JsonNode fetchCatalog() throws Exception {
        String response = mockMvc.perform(get("/api/v1/foods"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(response);
    }

    private String registerAndGetAccessToken(String name, String email) throws Exception {
        String payload = """
                {
                  "name": "%s",
                  "email": "%s",
                  "password": "SenhaForte123"
                }
                """.formatted(name, email);

        String response = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        return objectMapper.readTree(response).get("accessToken").asText();
    }
}
