package br.com.rendeprato.api.planner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
class BasketSwapIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void shouldSuggestCompatibleSubstitutionsAndApplyOneClickSwapWithoutAuthentication() throws Exception {
        JsonNode catalog = fetchCatalog(null);
        Map<Long, Set<String>> tagsByFoodId = indexCatalogTags(catalog);

        JsonNode proteins = fetchCatalog("PROTEINA");
        JsonNode expensiveProtein = findExtremePriceFood(proteins, true);
        long expensiveProteinId = expensiveProtein.get("id").asLong();
        BigDecimal expensivePrice = new BigDecimal(expensiveProtein.get("defaultPriceBrl").asText());

        JsonNode carbs = fetchCatalog("CARBOIDRATO");
        JsonNode carbFood = carbs.get(0);
        long carbFoodId = carbFood.get("id").asLong();

        // 1. Fluxo ponta a ponta: simular cesta -> substituir uma proteina por outra da mesma categoria -> aplicar troca
        String simJson = mockMvc.perform(post("/api/v1/planner/simulate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "weeklyBudgetBrl": 140.00,
                                  "goal": "HIPERTROFIA",
                                  "excludedTags": ["lactose", "peixe"],
                                  "customPricesBrl": {
                                    "%d": 0.99
                                  }
                                }
                                """.formatted(expensiveProteinId)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        JsonNode simulatedBasket = objectMapper.readTree(simJson).get("shoppingList");
        JsonNode proteinInSim = null;
        List<Long> otherBasketIds = new ArrayList<>();
        List<String> basketItemsJson = new ArrayList<>();
        BigDecimal otherItemsSum = BigDecimal.ZERO;

        for (JsonNode item : simulatedBasket) {
            long fid = item.get("foodId").asLong();
            int qty = item.get("quantity").asInt();
            if (proteinInSim == null && "PROTEINA".equals(item.get("category").asText()) && fid != expensiveProteinId) {
                proteinInSim = item;
                basketItemsJson.add("{\"foodId\":" + fid + ",\"quantity\":" + qty + "}");
            } else if (fid == expensiveProteinId) {
                // Substitui o preco de volta ao normal na consulta de alternativas abaixo usando outro item da cesta
                otherBasketIds.add(fid);
                basketItemsJson.add("{\"foodId\":" + fid + ",\"quantity\":" + qty + "}");
                otherItemsSum = otherItemsSum.add(expensivePrice.multiply(BigDecimal.valueOf(qty)));
            } else {
                otherBasketIds.add(fid);
                basketItemsJson.add("{\"foodId\":" + fid + ",\"quantity\":" + qty + "}");
                otherItemsSum = otherItemsSum.add(new BigDecimal(item.get("totalPriceBrl").asText()));
            }
        }
        assertThat(proteinInSim).isNotNull();
        long originFoodId = proteinInSim.get("foodId").asLong();
        int originQty = proteinInSim.get("quantity").asInt();

        // Promove expensiveProteinId apenas como origem cara (R$ 45,00) para exercitar excludeFoodIds e economia real
        String substitutionsPayload = """
                {
                  "targetFoodId": %d,
                  "currentQuantity": %d,
                  "excludeFoodIds": %s,
                  "excludedTags": ["lactose", "peixe"],
                  "customPricesBrl": {
                    "%d": 45.00
                  }
                }
                """.formatted(originFoodId, originQty, objectMapper.writeValueAsString(otherBasketIds), originFoodId);

        String subJson = mockMvc.perform(post("/api/v1/planner/substitutions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(substitutionsPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetFoodId").value(originFoodId))
                .andExpect(jsonPath("$.category").value("PROTEINA"))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        JsonNode subTree = objectMapper.readTree(subJson);
        JsonNode alternatives = subTree.get("alternatives");
        assertThat(alternatives).isNotEmpty();

        for (JsonNode alt : alternatives) {
            long altFoodId = alt.get("foodId").asLong();
            assertThat(altFoodId).isNotEqualTo(originFoodId);
            assertThat(otherBasketIds).doesNotContain(altFoodId);
            assertThat(alt.get("category").asText()).isEqualTo("PROTEINA");
            assertThat(new BigDecimal(alt.get("priceDeltaBrl").asText())).isLessThanOrEqualTo(BigDecimal.ZERO);
            assertThat(tagsByFoodId.getOrDefault(altFoodId, Set.of())).doesNotContain("lactose", "peixe");
        }

        JsonNode chosenAlt = alternatives.get(0);
        long chosenAltId = chosenAlt.get("foodId").asLong();
        int chosenAltQty = chosenAlt.get("suggestedQuantity").asInt();
        BigDecimal chosenAltTotalPrice = new BigDecimal(chosenAlt.get("totalPriceBrl").asText());

        // 2. Aplicar troca em 1 clique sobre a cesta simulada completa preservando os demais itens
        BigDecimal weeklyBudget = otherItemsSum.add(chosenAltTotalPrice).add(new BigDecimal("30.00"));
        String swapPayload = """
                {
                  "weeklyBudgetBrl": %s,
                  "goal": "HIPERTROFIA",
                  "excludedTags": ["lactose", "peixe"],
                  "currentBasket": [%s],
                  "fromFoodId": %d,
                  "toFoodId": %d,
                  "targetQuantity": %d
                }
                """.formatted(weeklyBudget.toPlainString(), String.join(",", basketItemsJson),
                originFoodId, chosenAltId, chosenAltQty);

        String swapJson = mockMvc.perform(post("/api/v1/planner/swap")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(swapPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shoppingList.length()").value(simulatedBasket.size()))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        JsonNode swapTree = objectMapper.readTree(swapJson);
        BigDecimal expectedTotal = otherItemsSum.add(chosenAltTotalPrice);
        assertThat(new BigDecimal(swapTree.get("estimatedTotalBrl").asText()))
                .isEqualByComparingTo(expectedTotal);
        assertThat(new BigDecimal(swapTree.get("remainingBudgetBrl").asText()))
                .isEqualByComparingTo(weeklyBudget.subtract(expectedTotal));

        // 3. Caso sem substituto mais barato (preco promocional R$ 0,50 torna impossivel existir substituto <= R$ 0,50)
        String noCheaperPayload = """
                {
                  "targetFoodId": %d,
                  "currentQuantity": 1,
                  "customPricesBrl": {
                    "%d": 0.50
                  }
                }
                """.formatted(carbFoodId, carbFoodId);

        mockMvc.perform(post("/api/v1/planner/substitutions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(noCheaperPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alternatives.length()").value(0))
                .andExpect(jsonPath("$.message").value(
                        "Nao ha substituto compativel de menor ou igual custo disponivel nesta categoria para os filtros atuais."));
    }

    @Test
    void shouldUseSavedUserPricesAndSavedPantryAutomaticallyInAuthenticatedSubstitutionsAndSwap() throws Exception {
        String token = registerAndGetAccessToken("Karina Troca", "karina.troca@example.com");

        JsonNode proteins = fetchCatalog("PROTEINA");
        long expensiveProteinId = findExtremePriceFood(proteins, true).get("id").asLong();
        long secondProteinId = proteins.get(0).get("id").asLong() == expensiveProteinId
                ? proteins.get(1).get("id").asLong()
                : proteins.get(0).get("id").asLong();

        JsonNode carbs = fetchCatalog("CARBOIDRATO");
        long pantryCarbId = carbs.get(0).get("id").asLong();

        // Salva preco personalizado de R$ 1,99 na segunda proteina e 500g de carboidrato na despensa
        mockMvc.perform(put("/api/v1/users/me/food-prices")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"foodId\":" + secondProteinId + ",\"priceBrl\":1.99}]}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/users/me/pantry")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"foodId\":" + pantryCarbId + ",\"availableGrams\":500}]}"))
                .andExpect(status().isOk());

        String subJson = mockMvc.perform(post("/api/v1/planner/substitutions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetFoodId\":" + expensiveProteinId + ",\"currentQuantity\":1,\"limit\":50}"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        JsonNode promoOption = findOptionByFoodId(objectMapper.readTree(subJson).get("alternatives"), secondProteinId);
        assertThat(promoOption).isNotNull();
        assertThat(new BigDecimal(promoOption.get("unitPriceBrl").asText())).isEqualByComparingTo("1.99");

        String swapPayload = """
                {
                  "weeklyBudgetBrl": 120.00,
                  "goal": "HIPERTROFIA",
                  "currentBasket": [
                    { "foodId": %d, "quantity": 1 }
                  ],
                  "fromFoodId": %d,
                  "toFoodId": %d,
                  "targetQuantity": 1
                }
                """.formatted(expensiveProteinId, expensiveProteinId, secondProteinId);

        String swapJson = mockMvc.perform(post("/api/v1/planner/swap")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(swapPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pantryItemsUsed.length()").value(1))
                .andExpect(jsonPath("$.pantryItemsUsed[0].foodId").value(pantryCarbId))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        assertThat(new BigDecimal(objectMapper.readTree(swapJson).get("estimatedTotalBrl").asText()))
                .isEqualByComparingTo("1.99");

        // Sobrescritas pontuais (customPricesBrl e pantryItems: []) sobrepoem os dados salvos sem alterar o banco
        String overrideSwapPayload = """
                {
                  "weeklyBudgetBrl": 120.00,
                  "goal": "HIPERTROFIA",
                  "customPricesBrl": {
                    "%d": 3.45
                  },
                  "pantryItems": [],
                  "currentBasket": [
                    { "foodId": %d, "quantity": 1 }
                  ],
                  "fromFoodId": %d,
                  "toFoodId": %d,
                  "targetQuantity": 1
                }
                """.formatted(secondProteinId, expensiveProteinId, expensiveProteinId, secondProteinId);

        String overrideSwapJson = mockMvc.perform(post("/api/v1/planner/swap")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(overrideSwapPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pantryItemsUsed.length()").value(0))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        assertThat(new BigDecimal(objectMapper.readTree(overrideSwapJson).get("estimatedTotalBrl").asText()))
                .isEqualByComparingTo("3.45");
    }

    @Test
    void shouldReturnProblemDetailOnInvalidSubstitutionsAndSwapRequests() throws Exception {
        JsonNode proteins = fetchCatalog("PROTEINA");
        long proteinA = proteins.get(0).get("id").asLong();
        long proteinB = proteins.get(1).get("id").asLong();
        long carbId = fetchCatalog("CARBOIDRATO").get(0).get("id").asLong();

        mockMvc.perform(post("/api/v1/planner/substitutions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetFoodId\":999999}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Recurso nao encontrado"));

        mockMvc.perform(post("/api/v1/planner/substitutions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetFoodId\":" + proteinA + ",\"currentQuantity\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Erro de validacao"));

        // Categoria incompativel -> 422
        mockMvc.perform(post("/api/v1/planner/swap")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"weeklyBudgetBrl\":100.00,\"goal\":\"HIPERTROFIA\",\"currentBasket\":[{\"foodId\":" + proteinA + ",\"quantity\":1}],\"fromFoodId\":" + proteinA + ",\"toFoodId\":" + carbId + "}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.title").value("Regra de negocio nao atendida"));

        // Estouro de weeklyBudgetBrl -> 422
        mockMvc.perform(post("/api/v1/planner/swap")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"weeklyBudgetBrl\":30.00,\"goal\":\"HIPERTROFIA\",\"customPricesBrl\":{\"" + proteinB + "\":45.00},\"currentBasket\":[{\"foodId\":" + proteinA + ",\"quantity\":1}],\"fromFoodId\":" + proteinA + ",\"toFoodId\":" + proteinB + ",\"targetQuantity\":1}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.title").value("Regra de negocio nao atendida"));

        // Alimento substituto inexistente -> 404
        mockMvc.perform(post("/api/v1/planner/swap")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"weeklyBudgetBrl\":100.00,\"goal\":\"HIPERTROFIA\",\"currentBasket\":[{\"foodId\":" + proteinA + ",\"quantity\":1}],\"fromFoodId\":" + proteinA + ",\"toFoodId\":999999}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Recurso nao encontrado"));
    }

    private JsonNode findOptionByFoodId(JsonNode array, long foodId) {
        for (JsonNode node : array) {
            if (node.get("foodId").asLong() == foodId) {
                return node;
            }
        }
        return null;
    }

    private JsonNode findExtremePriceFood(JsonNode foods, boolean max) {
        JsonNode chosen = foods.get(0);
        BigDecimal extreme = new BigDecimal(chosen.get("defaultPriceBrl").asText());
        for (JsonNode f : foods) {
            BigDecimal price = new BigDecimal(f.get("defaultPriceBrl").asText());
            if ((max && price.compareTo(extreme) > 0) || (!max && price.compareTo(extreme) < 0)) {
                extreme = price;
                chosen = f;
            }
        }
        return chosen;
    }

    private Map<Long, Set<String>> indexCatalogTags(JsonNode catalog) {
        Map<Long, Set<String>> map = new HashMap<>();
        for (JsonNode food : catalog) {
            Set<String> tags = new HashSet<>();
            for (JsonNode t : food.get("restrictionTags")) {
                tags.add(t.asText());
            }
            map.put(food.get("id").asLong(), tags);
        }
        return map;
    }

    private JsonNode fetchCatalog(String category) throws Exception {
        String path = category == null ? "/api/v1/foods" : "/api/v1/foods?category=" + category;
        String response = mockMvc.perform(get(path))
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
