package br.com.rendeprato.api.plan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WeeklyPlanIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void shouldRequireAuthAndRunFullWeeklyPlanHistoryMarketModeDuplicateAndIsolationFlow() throws Exception {
        mockMvc.perform(get("/api/v1/plans"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Nao autenticado"));

        String tokenUserA = registerAndGetAccessToken("Livia Mercado", "livia.mercado@example.com");
        String tokenUserB = registerAndGetAccessToken("Marcos Isolado", "marcos.isolado@example.com");

        JsonNode catalog = fetchCatalog();
        long firstFoodId = catalog.get(0).get("id").asLong();
        long secondFoodId = catalog.get(1).get("id").asLong();
        long thirdFoodId = catalog.get(2).get("id").asLong();

        // 1. Criar plano semanal (201)
        String createPayload = """
                {
                  "title": "Compras da Semana",
                  "goal": "HIPERTROFIA",
                  "weeklyBudgetBrl": 40.00,
                  "targetDailyProteinGrams": 90,
                  "excludedTags": ["lactose"],
                  "items": [
                    { "foodId": %d, "quantity": 1, "unitPriceBrl": 20.00 },
                    { "foodId": %d, "quantity": 1, "unitPriceBrl": 10.00 }
                  ],
                  "pantryItems": [
                    { "foodId": %d, "availableGrams": 500 }
                  ]
                }
                """.formatted(firstFoodId, secondFoodId, thirdFoodId);

        String createdJson = mockMvc.perform(post("/api/v1/plans")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Compras da Semana"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.totalItemsCount").value(2))
                .andExpect(jsonPath("$.checkedItemsCount").value(0))
                .andExpect(jsonPath("$.overBudget").value(false))
                .andExpect(jsonPath("$.pantryItemsUsed.length()").value(1))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        JsonNode createdTree = objectMapper.readTree(createdJson);
        long planId = createdTree.get("id").asLong();
        assertThat(new BigDecimal(createdTree.get("estimatedTotalBrl").asText())).isEqualByComparingTo("30.00");
        assertThat(new BigDecimal(createdTree.get("checkedItemsTotalBrl").asText())).isEqualByComparingTo("0.00");

        long firstPlanItemId = findPlanItemIdByFoodId(createdTree, firstFoodId);
        long secondPlanItemId = findPlanItemIdByFoodId(createdTree, secondFoodId);

        // 2. Listar historico (200) e abrir detalhes (200)
        mockMvc.perform(get("/api/v1/plans")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(planId))
                .andExpect(jsonPath("$[0].title").value("Compras da Semana"));

        mockMvc.perform(get("/api/v1/plans/" + planId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(planId))
                .andExpect(jsonPath("$.items.length()").value(2));

        // 3. Modo Mercado: marcar item no carrinho + atualizar preco real estourando orcamento e sincronizando user_food_prices
        String marketPatch1 = """
                {
                  "checked": true,
                  "unitPriceBrl": 35.00
                }
                """;

        String afterMarket1 = mockMvc.perform(patch("/api/v1/plans/" + planId + "/items/" + firstPlanItemId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(marketPatch1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkedItemsCount").value(1))
                .andExpect(jsonPath("$.overBudget").value(true))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        JsonNode marketTree1 = objectMapper.readTree(afterMarket1);
        assertThat(new BigDecimal(marketTree1.get("checkedItemsTotalBrl").asText())).isEqualByComparingTo("35.00");
        assertThat(new BigDecimal(marketTree1.get("estimatedTotalBrl").asText())).isEqualByComparingTo("45.00");
        assertThat(new BigDecimal(marketTree1.get("remainingBudgetBrl").asText())).isEqualByComparingTo("-5.00");

        // Preco personalizado sincronizado automaticamente em /api/v1/users/me/food-prices
        String savedPricesJson = mockMvc.perform(get("/api/v1/users/me/food-prices")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].foodId").value(firstFoodId))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        assertThat(new BigDecimal(objectMapper.readTree(savedPricesJson).get(0).get("customPriceBrl").asText()))
                .isEqualByComparingTo("35.00");

        // Atualizar segundo item com quantity = 2 e saveAsCustomPrice: false nao grava em user_food_prices
        String afterMarket2 = mockMvc.perform(patch("/api/v1/plans/" + planId + "/items/" + secondPlanItemId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"checked\":true,\"unitPriceBrl\":12.00,\"quantity\":2,\"saveAsCustomPrice\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkedItemsCount").value(2))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        assertThat(new BigDecimal(objectMapper.readTree(afterMarket2).get("estimatedTotalBrl").asText()))
                .isEqualByComparingTo("59.00");

        // PATCH vazio no Modo Mercado deve falhar com 422 ProblemDetail
        mockMvc.perform(patch("/api/v1/plans/" + planId + "/items/" + secondPlanItemId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.title").value("Regra de negocio nao atendida"));

        mockMvc.perform(get("/api/v1/users/me/food-prices")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // 4. Concluir plano -> bloqueia edicao (422) -> reabrir (ACTIVE)
        mockMvc.perform(patch("/api/v1/plans/" + planId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(patch("/api/v1/plans/" + planId + "/items/" + firstPlanItemId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"checked\":false}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422));

        mockMvc.perform(patch("/api/v1/plans/" + planId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        // 5. Duplicar plano -> nova semana ACTIVE com checked = false e ordenacao mais recente primeiro
        String duplicatedJson = mockMvc.perform(post("/api/v1/plans/" + planId + "/duplicate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Semana Seguinte\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Semana Seguinte"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.checkedItemsCount").value(0))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        long duplicatedId = objectMapper.readTree(duplicatedJson).get("id").asLong();
        assertThat(duplicatedId).isNotEqualTo(planId);

        mockMvc.perform(get("/api/v1/plans")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(duplicatedId))
                .andExpect(jsonPath("$[1].id").value(planId));

        // 6. Isolamento estrito anti-IDOR: Usuario B nao ve nem altera planos de Usuario A (404)
        mockMvc.perform(get("/api/v1/plans")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/api/v1/plans/" + planId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserB))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        mockMvc.perform(patch("/api/v1/plans/" + planId + "/items/" + firstPlanItemId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"checked\":false}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/v1/plans/" + planId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/plans/" + planId + "/duplicate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserB))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/v1/plans/" + planId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserB))
                .andExpect(status().isNotFound());

        // 7. Excluir plano de Usuario A (204) -> GET seguinte retorna 404
        mockMvc.perform(delete("/api/v1/plans/" + planId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/plans/" + planId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldReturnProblemDetailOnInvalidCreateOrMarketPayloads() throws Exception {
        String token = registerAndGetAccessToken("Nadia Validacao", "nadia.validacao@example.com");
        long validFoodId = fetchCatalog().get(0).get("id").asLong();

        mockMvc.perform(post("/api/v1/plans")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"goal\":\"HIPERTROFIA\",\"weeklyBudgetBrl\":10.00,\"items\":[{\"foodId\":" + validFoodId + ",\"quantity\":1}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Erro de validacao"));

        mockMvc.perform(post("/api/v1/plans")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"goal\":\"HIPERTROFIA\",\"weeklyBudgetBrl\":100.00,\"items\":[{\"foodId\":" + validFoodId + ",\"quantity\":1},{\"foodId\":" + validFoodId + ",\"quantity\":2}]}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.title").value("Regra de negocio nao atendida"));

        mockMvc.perform(post("/api/v1/plans")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"goal\":\"HIPERTROFIA\",\"weeklyBudgetBrl\":100.00,\"items\":[{\"foodId\":999999,\"quantity\":1}]}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Recurso nao encontrado"));

        // Criacao sem title e sem unitPriceBrl assume titulo padrao e Preco de Referencia, e PATCH vazio retorna 422
        String defaultTitleJson = mockMvc.perform(post("/api/v1/plans")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"goal\":\"ECONOMIA_SAUDAVEL\",\"weeklyBudgetBrl\":100.00,\"items\":[{\"foodId\":" + validFoodId + ",\"quantity\":1}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Plano Semanal"))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        JsonNode defaultPlanTree = objectMapper.readTree(defaultTitleJson);
        long defaultPlanId = defaultPlanTree.get("id").asLong();
        long defaultItemId = defaultPlanTree.get("items").get(0).get("id").asLong();

        mockMvc.perform(patch("/api/v1/plans/" + defaultPlanId + "/items/" + defaultItemId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.title").value("Regra de negocio nao atendida"));
    }

    private long findPlanItemIdByFoodId(JsonNode planTree, long foodId) {
        for (JsonNode item : planTree.get("items")) {
            if (item.get("foodId").asLong() == foodId) {
                return item.get("id").asLong();
            }
        }
        throw new IllegalStateException("Plan item not found for foodId: " + foodId);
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
