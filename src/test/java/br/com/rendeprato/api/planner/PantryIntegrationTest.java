package br.com.rendeprato.api.planner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.rendeprato.api.food.FoodCategory;
import br.com.rendeprato.api.food.FoodItem;
import br.com.rendeprato.api.food.FoodRepository;
import br.com.rendeprato.api.food.MarketSection;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PantryIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private FoodRepository foodRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldRequireAuthAndAllowBatchUpsertIsolatedListingAndResetOfUserPantry() throws Exception {
        mockMvc.perform(get("/api/v1/users/me/pantry"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Nao autenticado"));

        String tokenUserA = registerAndGetAccessToken("Fernanda Cozinha", "fernanda.cozinha@example.com");
        String tokenUserB = registerAndGetAccessToken("Gabriel Vizinho", "gabriel.vizinho@example.com");

        JsonNode catalog = fetchCatalog();
        long firstFoodId = catalog.get(0).get("id").asLong();
        String firstFoodName = catalog.get(0).get("name").asText();
        int firstUnitGrams = catalog.get(0).get("unitGrams").asInt();
        long secondFoodId = catalog.get(1).get("id").asLong();

        String upsertBatchPayload = """
                {
                  "items": [
                    { "foodId": %d, "availableGrams": 750 },
                    { "foodId": %d, "availableGrams": 400 }
                  ]
                }
                """.formatted(secondFoodId, firstFoodId);

        mockMvc.perform(put("/api/v1/users/me/pantry")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(upsertBatchPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].foodId").value(firstFoodId))
                .andExpect(jsonPath("$[0].foodName").value(firstFoodName))
                .andExpect(jsonPath("$[0].category").isNotEmpty())
                .andExpect(jsonPath("$[0].unitLabel").isNotEmpty())
                .andExpect(jsonPath("$[0].unitGrams").value(firstUnitGrams))
                .andExpect(jsonPath("$[0].availableGrams").value(400))
                .andExpect(jsonPath("$[0].updatedAt").isNotEmpty())
                .andExpect(jsonPath("$[1].foodId").value(secondFoodId))
                .andExpect(jsonPath("$[1].availableGrams").value(750));

        // Isolamento multiusuario
        mockMvc.perform(get("/api/v1/users/me/pantry")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // Upsert parcial atualiza o primeiro item mantendo o segundo salvo
        String updateSinglePayload = """
                {
                  "items": [
                    { "foodId": %d, "availableGrams": 950 }
                  ]
                }
                """.formatted(firstFoodId);

        mockMvc.perform(put("/api/v1/users/me/pantry")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateSinglePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].availableGrams").value(950))
                .andExpect(jsonPath("$[1].availableGrams").value(750));

        // Remocao unitaria idempotente
        mockMvc.perform(delete("/api/v1/users/me/pantry/" + firstFoodId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/v1/users/me/pantry/" + firstFoodId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/users/me/pantry")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].foodId").value(secondFoodId));

        // Limpeza total da despensa
        mockMvc.perform(delete("/api/v1/users/me/pantry")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/users/me/pantry")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void shouldSupportAnonymousPantryApplySavedPantryWhenAuthenticatedAndRespectRequestOverride() throws Exception {
        String baseSimPayload = """
                {
                  "weeklyBudgetBrl": 130.00,
                  "goal": "HIPERTROFIA"
                }
                """;

        String baselineJson = mockMvc.perform(post("/api/v1/planner/simulate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(baseSimPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pantryItemsUsed.length()").value(0))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        JsonNode baselineList = objectMapper.readTree(baselineJson).get("shoppingList");
        long firstBasketFoodId = baselineList.get(0).get("foodId").asLong();
        long secondBasketFoodId = baselineList.get(1).get("foodId").asLong();

        JsonNode firstCatalogFood = findCatalogFood(fetchCatalog(), firstBasketFoodId);
        int unitGrams = firstCatalogFood.get("unitGrams").asInt();
        int capUnits = unitGrams <= 500 ? 4 : 3;
        int fullCapGrams = capUnits * unitGrams;

        // 1. Visitante anonimo informando pantryItems diretamente no request
        String anonWithPantryPayload = """
                {
                  "weeklyBudgetBrl": 130.00,
                  "goal": "HIPERTROFIA",
                  "pantryItems": [
                    { "foodId": %d, "availableGrams": %d }
                  ]
                }
                """.formatted(firstBasketFoodId, fullCapGrams);

        String anonWithPantryJson = mockMvc.perform(post("/api/v1/planner/simulate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(anonWithPantryPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pantryItemsUsed.length()").value(1))
                .andExpect(jsonPath("$.pantryItemsUsed[0].foodId").value(firstBasketFoodId))
                .andExpect(jsonPath("$.pantryItemsUsed[0].availableGrams").value(fullCapGrams))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        JsonNode anonPantryTree = objectMapper.readTree(anonWithPantryJson);
        assertThat(containsFoodInShoppingList(anonPantryTree, firstBasketFoodId)).isFalse();
        assertShoppingSumMatchesTotal(anonPantryTree);

        // 2. Usuario autenticado aplica automaticamente sua despensa salva quando pantryItems e omitido
        String tokenUserA = registerAndGetAccessToken("Helena Despensa", "helena.despensa@example.com");
        String tokenUserB = registerAndGetAccessToken("Igor SemDespensa", "igor.semdespensa@example.com");

        String savePantryPayload = """
                {
                  "items": [
                    { "foodId": %d, "availableGrams": %d },
                    { "foodId": %d, "availableGrams": 500 }
                  ]
                }
                """.formatted(firstBasketFoodId, fullCapGrams, secondBasketFoodId);

        mockMvc.perform(put("/api/v1/users/me/pantry")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(savePantryPayload))
                .andExpect(status().isOk());

        String authAutoPantryJson = mockMvc.perform(post("/api/v1/planner/simulate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(baseSimPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pantryItemsUsed.length()").value(2))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        JsonNode authAutoTree = objectMapper.readTree(authAutoPantryJson);
        assertThat(containsFoodInShoppingList(authAutoTree, firstBasketFoodId)).isFalse();
        assertShoppingSumMatchesTotal(authAutoTree);

        // 3. Enviar pantryItems explicito (nao vazio ou lista vazia []) substitui o snapshot salvo sem mesclar nem apagar do banco
        String explicitOverridePantryPayload = """
                {
                  "weeklyBudgetBrl": 130.00,
                  "goal": "HIPERTROFIA",
                  "pantryItems": [
                    { "foodId": %d, "availableGrams": 650 }
                  ]
                }
                """.formatted(secondBasketFoodId);

        mockMvc.perform(post("/api/v1/planner/simulate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(explicitOverridePantryPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pantryItemsUsed.length()").value(1))
                .andExpect(jsonPath("$.pantryItemsUsed[0].foodId").value(secondBasketFoodId))
                .andExpect(jsonPath("$.pantryItemsUsed[0].availableGrams").value(650));

        String explicitEmptyPantryPayload = """
                {
                  "weeklyBudgetBrl": 130.00,
                  "goal": "HIPERTROFIA",
                  "pantryItems": []
                }
                """;

        mockMvc.perform(post("/api/v1/planner/simulate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(explicitEmptyPantryPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pantryItemsUsed.length()").value(0));

        mockMvc.perform(get("/api/v1/users/me/pantry")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // 4. Usuario B nao sofre interferencia da despensa salva de Helena
        mockMvc.perform(post("/api/v1/planner/simulate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenUserB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(baseSimPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pantryItemsUsed.length()").value(0));
    }

    @Test
    void shouldReturnProblemDetailOnInvalidPantryPayloadsInEndpointsAndSimulation() throws Exception {
        String token = registerAndGetAccessToken("Julia Erros", "julia.erros@example.com");
        long validFoodId = fetchCatalog().get(0).get("id").asLong();

        mockMvc.perform(put("/api/v1/users/me/pantry")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"foodId\":" + validFoodId + ",\"availableGrams\":0}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Erro de validacao"));

        mockMvc.perform(put("/api/v1/users/me/pantry")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"foodId\":" + validFoodId + ",\"availableGrams\":300},{\"foodId\":" + validFoodId + ",\"availableGrams\":500}]}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.title").value("Regra de negocio nao atendida"));

        mockMvc.perform(put("/api/v1/users/me/pantry")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"foodId\":999999,\"availableGrams\":500}]}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Recurso nao encontrado"));

        mockMvc.perform(post("/api/v1/planner/simulate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"weeklyBudgetBrl\":100.00,\"goal\":\"HIPERTROFIA\",\"pantryItems\":[{\"foodId\":999999,\"availableGrams\":500}]}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Recurso nao encontrado"));

        mockMvc.perform(post("/api/v1/planner/simulate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"weeklyBudgetBrl\":100.00,\"goal\":\"HIPERTROFIA\",\"pantryItems\":[{\"foodId\":" + validFoodId + ",\"availableGrams\":200},{\"foodId\":" + validFoodId + ",\"availableGrams\":300}]}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.title").value("Regra de negocio nao atendida"));

        mockMvc.perform(post("/api/v1/planner/simulate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"weeklyBudgetBrl\":100.00,\"goal\":\"HIPERTROFIA\",\"pantryItems\":[{\"foodId\":" + validFoodId + ",\"availableGrams\":0}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Erro de validacao"));

        FoodItem inactiveFood = foodRepository.saveAndFlush(new FoodItem(
                "Alimento descontinuado teste despensa",
                FoodCategory.CARBOIDRATO,
                MarketSection.MERCEARIA,
                new BigDecimal("300.00"),
                new BigDecimal("8.00"),
                new BigDecimal("65.00"),
                new BigDecimal("1.00"),
                new BigDecimal("2.00"),
                "pacote 500g",
                500,
                new BigDecimal("6.50"),
                ""));
        jdbcTemplate.update("UPDATE foods SET active = false WHERE id = ?", inactiveFood.getId());

        mockMvc.perform(put("/api/v1/users/me/pantry")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"foodId\":" + inactiveFood.getId() + ",\"availableGrams\":500}]}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Recurso nao encontrado"));

        mockMvc.perform(post("/api/v1/planner/simulate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"weeklyBudgetBrl\":100.00,\"goal\":\"HIPERTROFIA\",\"pantryItems\":[{\"foodId\":" + inactiveFood.getId() + ",\"availableGrams\":500}]}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Recurso nao encontrado"));
    }

    private void assertShoppingSumMatchesTotal(JsonNode simulationTree) {
        BigDecimal sum = BigDecimal.ZERO;
        for (JsonNode item : simulationTree.get("shoppingList")) {
            sum = sum.add(new BigDecimal(item.get("totalPriceBrl").asText()));
        }
        BigDecimal estimatedTotal = new BigDecimal(simulationTree.get("estimatedTotalBrl").asText());
        BigDecimal weeklyBudget = new BigDecimal(simulationTree.get("weeklyBudgetBrl").asText());
        BigDecimal remaining = new BigDecimal(simulationTree.get("remainingBudgetBrl").asText());
        assertThat(estimatedTotal).isEqualByComparingTo(sum);
        assertThat(remaining).isEqualByComparingTo(weeklyBudget.subtract(sum));
    }

    private boolean containsFoodInShoppingList(JsonNode simulationTree, long foodId) {
        for (JsonNode item : simulationTree.get("shoppingList")) {
            if (item.get("foodId").asLong() == foodId) {
                return true;
            }
        }
        return false;
    }

    private JsonNode findCatalogFood(JsonNode catalog, long foodId) {
        for (JsonNode item : catalog) {
            if (item.get("foodId") != null && item.get("foodId").asLong() == foodId) {
                return item;
            }
            if (item.get("id") != null && item.get("id").asLong() == foodId) {
                return item;
            }
        }
        throw new IllegalStateException("Food not found in catalog: " + foodId);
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
