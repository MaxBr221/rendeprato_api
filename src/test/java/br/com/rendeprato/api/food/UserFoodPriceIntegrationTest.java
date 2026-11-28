package br.com.rendeprato.api.food;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
class UserFoodPriceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void shouldRequireAuthAndAllowBatchUpsertIsolatedListingAndResetOfUserFoodPrices() throws Exception {
        mockMvc.perform(get("/api/v1/users/me/food-prices"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Nao autenticado"));

        String tokenUserA = registerAndGetAccessToken("Ana Mercado", "ana.mercado@example.com");
        String tokenUserB = registerAndGetAccessToken("Beto Outro", "beto.outro@example.com");

        JsonNode catalog = fetchCatalog();
        long firstFoodId = catalog.get(0).get("id").asLong();
        String firstFoodName = catalog.get(0).get("name").asText();
        BigDecimal firstDefaultPrice = new BigDecimal(catalog.get(0).get("defaultPriceBrl").asText());
        long secondFoodId = catalog.get(1).get("id").asLong();

        String upsertBatchPayload = """
                {
                  "items": [
                    { "foodId": %d, "priceBrl": 19.90 },
                    { "foodId": %d, "priceBrl": 8.45 }
                  ]
                }
                """.formatted(secondFoodId, firstFoodId);

        String initialUpsertJson = mockMvc.perform(put("/api/v1/users/me/food-prices")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(upsertBatchPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].foodId").value(firstFoodId))
                .andExpect(jsonPath("$[0].foodName").value(firstFoodName))
                .andExpect(jsonPath("$[0].unitLabel").isNotEmpty())
                .andExpect(jsonPath("$[0].updatedAt").isNotEmpty())
                .andExpect(jsonPath("$[1].foodId").value(secondFoodId))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        JsonNode initialList = objectMapper.readTree(initialUpsertJson);
        assertThat(new BigDecimal(initialList.get(0).get("defaultPriceBrl").asText()))
                .isEqualByComparingTo(firstDefaultPrice);
        assertThat(new BigDecimal(initialList.get(0).get("customPriceBrl").asText()))
                .isEqualByComparingTo("8.45");
        assertThat(new BigDecimal(initialList.get(1).get("customPriceBrl").asText()))
                .isEqualByComparingTo("19.90");

        // Outro usuario nao enxerga os precos salvos de Ana
        mockMvc.perform(get("/api/v1/users/me/food-prices")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // Upsert parcial atualiza o primeiro item mantendo o segundo salvo
        String updateSingleInBatch = """
                {
                  "items": [
                    { "foodId": %d, "priceBrl": 9.15 }
                  ]
                }
                """.formatted(firstFoodId);

        String listAfterUpdateJson = mockMvc.perform(put("/api/v1/users/me/food-prices")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateSingleInBatch))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        JsonNode updatedList = objectMapper.readTree(listAfterUpdateJson);
        assertThat(new BigDecimal(updatedList.get(0).get("customPriceBrl").asText()))
                .isEqualByComparingTo("9.15");
        assertThat(new BigDecimal(updatedList.get(1).get("customPriceBrl").asText()))
                .isEqualByComparingTo("19.90");

        // Reset unitario remove apenas o primeiro item e permanece idempotente ao repetir
        mockMvc.perform(delete("/api/v1/users/me/food-prices/" + firstFoodId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/v1/users/me/food-prices/" + firstFoodId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/users/me/food-prices")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].foodId").value(secondFoodId));

        // Reset total limpa todos os precos do usuario A
        mockMvc.perform(delete("/api/v1/users/me/food-prices")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/users/me/food-prices")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void shouldApplySavedPricesInAuthenticatedSimulationAllowRequestOverrideAndKeepAnonymousIntact() throws Exception {
        String baseSimPayload = """
                {
                  "weeklyBudgetBrl": 130.00,
                  "goal": "HIPERTROFIA"
                }
                """;

        String anonSimJson = mockMvc.perform(post("/api/v1/planner/simulate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(baseSimPayload))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        JsonNode anonShoppingList = objectMapper.readTree(anonSimJson).get("shoppingList");
        JsonNode anonItem = anonShoppingList.get(0);
        long targetFoodId = anonItem.get("foodId").asLong();
        BigDecimal referenceUnitPrice = new BigDecimal(anonItem.get("unitPriceBrl").asText());

        JsonNode secondAnonItem = anonShoppingList.get(1);
        long secondSavedFoodId = secondAnonItem.get("foodId").asLong();

        String tokenUserA = registerAndGetAccessToken("Carla Promo", "carla.promo@example.com");
        String tokenUserB = registerAndGetAccessToken("Diego Padrao", "diego.padrao@example.com");

        String saveSavedPricePayload = """
                {
                  "items": [
                    { "foodId": %d, "priceBrl": 1.50 },
                    { "foodId": %d, "priceBrl": 2.10 }
                  ]
                }
                """.formatted(targetFoodId, secondSavedFoodId);

        mockMvc.perform(put("/api/v1/users/me/food-prices")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(saveSavedPricePayload))
                .andExpect(status().isOk());

        // Simulacao autenticada de Carla usa automaticamente R$ 1,50 e R$ 2,10 salvos em user_food_prices
        String authSimJson = mockMvc.perform(post("/api/v1/planner/simulate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(baseSimPayload))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        JsonNode authSimTree = objectMapper.readTree(authSimJson);
        JsonNode itemInCarlaBasket = findBasketItem(authSimTree, targetFoodId);
        assertThat(itemInCarlaBasket).isNotNull();
        assertThat(new BigDecimal(itemInCarlaBasket.get("unitPriceBrl").asText()))
                .isEqualByComparingTo("1.50");
        JsonNode secondItemInCarlaBasket = findBasketItem(authSimTree, secondSavedFoodId);
        assertThat(secondItemInCarlaBasket).isNotNull();
        assertThat(new BigDecimal(secondItemInCarlaBasket.get("unitPriceBrl").asText()))
                .isEqualByComparingTo("2.10");

        // Sobrescrita pontual de apenas 1 item vence R$ 1,50 mas preserva R$ 2,10 do segundo item salvo
        String overrideSimPayload = """
                {
                  "weeklyBudgetBrl": 130.00,
                  "goal": "HIPERTROFIA",
                  "customPricesBrl": {
                    "%d": 2.75
                  }
                }
                """.formatted(targetFoodId);

        String overrideSimJson = mockMvc.perform(post("/api/v1/planner/simulate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(overrideSimPayload))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        JsonNode overrideTree = objectMapper.readTree(overrideSimJson);
        JsonNode overriddenItem = findBasketItem(overrideTree, targetFoodId);
        assertThat(overriddenItem).isNotNull();
        assertThat(new BigDecimal(overriddenItem.get("unitPriceBrl").asText()))
                .isEqualByComparingTo("2.75");
        JsonNode preservedSecondItem = findBasketItem(overrideTree, secondSavedFoodId);
        assertThat(preservedSecondItem).isNotNull();
        assertThat(new BigDecimal(preservedSecondItem.get("unitPriceBrl").asText()))
                .isEqualByComparingTo("2.10");

        // Precos salvos de Carla permanecem intactos no banco
        String persistedAfterOverride = mockMvc.perform(get("/api/v1/users/me/food-prices")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        JsonNode persistedArray = objectMapper.readTree(persistedAfterOverride);
        assertThat(persistedArray).hasSize(2);
        for (JsonNode entry : persistedArray) {
            if (entry.get("foodId").asLong() == targetFoodId) {
                assertThat(new BigDecimal(entry.get("customPriceBrl").asText()))
                        .isEqualByComparingTo("1.50");
            }
        }

        // Simulacao anonima e simulacao de outro usuario continuam usando o Preco de Referencia
        String anonAfterJson = mockMvc.perform(post("/api/v1/planner/simulate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(baseSimPayload))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        JsonNode anonItemAfter = findBasketItem(objectMapper.readTree(anonAfterJson), targetFoodId);
        assertThat(new BigDecimal(anonItemAfter.get("unitPriceBrl").asText()))
                .isEqualByComparingTo(referenceUnitPrice);

        String userBSimJson = mockMvc.perform(post("/api/v1/planner/simulate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(baseSimPayload))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        JsonNode userBItem = findBasketItem(objectMapper.readTree(userBSimJson), targetFoodId);
        assertThat(new BigDecimal(userBItem.get("unitPriceBrl").asText()))
                .isEqualByComparingTo(referenceUnitPrice);
    }

    @Test
    void shouldReturnProblemDetailOnInvalidPriceDuplicateFoodOrNonexistentFood() throws Exception {
        String token = registerAndGetAccessToken("Elisa Validacao", "elisa.validacao@example.com");
        long validFoodId = fetchCatalog().get(0).get("id").asLong();

        mockMvc.perform(put("/api/v1/users/me/food-prices")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"foodId\":" + validFoodId + ",\"priceBrl\":0.00}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Erro de validacao"));

        mockMvc.perform(put("/api/v1/users/me/food-prices")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"foodId\":" + validFoodId + ",\"priceBrl\":10.00},{\"foodId\":" + validFoodId + ",\"priceBrl\":12.00}]}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.title").value("Regra de negocio nao atendida"));

        mockMvc.perform(put("/api/v1/users/me/food-prices")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"foodId\":999999,\"priceBrl\":10.00}]}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Recurso nao encontrado"));

        mockMvc.perform(delete("/api/v1/users/me/food-prices/abc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Erro de validacao"));

        mockMvc.perform(post("/api/v1/planner/simulate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"weeklyBudgetBrl\":100.00,\"goal\":\"HIPERTROFIA\",\"customPricesBrl\":{\"" + validFoodId + "\":0.001}}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.title").value("Regra de negocio nao atendida"));
    }

    private JsonNode findBasketItem(JsonNode simulationNode, long foodId) {
        for (JsonNode item : simulationNode.get("shoppingList")) {
            if (item.get("foodId").asLong() == foodId) {
                return item;
            }
        }
        return null;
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

    private JsonNode fetchCatalog() throws Exception {
        String response = mockMvc.perform(get("/api/v1/foods"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(response);
    }
}
