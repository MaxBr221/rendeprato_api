package br.com.rendeprato.api.food;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TacoAndFoodCatalogIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void shouldReturnPaginatedOfficialTacoReferenceWithAll597Items() throws Exception {
        mockMvc.perform(get("/api/v1/taco")
                        .param("page", "0")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(597))
                .andExpect(jsonPath("$.totalPages").value(30))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.content", hasSize(20)))
                .andExpect(jsonPath("$.content[0].tacoCode").value(1))
                .andExpect(jsonPath("$.content[0].description").value("Arroz, integral, cozido"))
                .andExpect(jsonPath("$.content[0].tacoCategory").value("Cereais e derivados"))
                .andExpect(jsonPath("$.content[0].kcalPer100g").value(123.53))
                .andExpect(jsonPath("$.content[0].proteinPer100g").value(2.59));
    }

    @Test
    void shouldFilterOfficialTacoReferenceByQueryAndCategory() throws Exception {
        mockMvc.perform(get("/api/v1/taco")
                        .param("q", "lentilha")
                        .param("category", "Leguminosas e derivados"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.content[*].description", hasItem("Lentilha, crua")))
                .andExpect(jsonPath("$.content[*].tacoCode", hasItem(578)));
    }

    @Test
    void shouldRejectInvalidTacoPaginationParameters() throws Exception {
        mockMvc.perform(get("/api/v1/taco")
                        .param("page", "-1")
                        .param("size", "200"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void shouldExpandPurchasableFoodsCatalogAcrossAllCategoriesAndSections() throws Exception {
        List<JsonNode> foods = fetchAllFoods();
        assertThat(foods).hasSize(113);

        Set<String> categories = foods.stream()
                .map(n -> n.get("category").asText())
                .collect(Collectors.toSet());
        assertThat(categories).containsExactlyInAnyOrder(
                "PROTEINA", "LEGUMINOSA", "CARBOIDRATO", "VEGETAL", "FRUTA", "GORDURA_BOA");

        Set<String> sections = foods.stream()
                .map(n -> n.get("marketSection").asText())
                .collect(Collectors.toSet());
        assertThat(sections).containsExactlyInAnyOrder(
                "ACOUGUE_OVOS", "HORTIFRUTI", "MERCEARIA", "LATICINIOS");

        assertThat(foods).allSatisfy(node -> {
            assertThat(node.get("unitGrams").asInt()).isPositive();
            assertThat(new BigDecimal(node.get("defaultPriceBrl").asText())).isPositive();
            assertThat(new BigDecimal(node.get("kcalPer100g").asText())).isGreaterThanOrEqualTo(BigDecimal.ZERO);
            assertThat(new BigDecimal(node.get("proteinPer100g").asText())).isGreaterThanOrEqualTo(BigDecimal.ZERO);
            assertThat(new BigDecimal(node.get("carbsPer100g").asText())).isGreaterThanOrEqualTo(BigDecimal.ZERO);
            assertThat(new BigDecimal(node.get("fatPer100g").asText())).isGreaterThanOrEqualTo(BigDecimal.ZERO);
            assertThat(new BigDecimal(node.get("fiberPer100g").asText())).isGreaterThanOrEqualTo(BigDecimal.ZERO);
            assertThat(node.has("tacoCode")).isTrue();
        });
    }

    @Test
    void shouldPreserveInitialV2FoodsAndDocumentTacoLinkageExceptions() throws Exception {
        List<JsonNode> foods = fetchAllFoods();

        long linkedToTaco = foods.stream()
                .filter(n -> !n.get("tacoCode").isNull() && n.get("tacoCode").asInt() >= 1)
                .count();
        assertThat(linkedToTaco).isEqualTo(112);

        assertFoodIdAndNamePreserved(foods, 1L, "Peito de frango sem pele");
        assertFoodIdAndNamePreserved(foods, 3L, "Ovo de galinha inteiro");
        assertFoodIdAndNamePreserved(foods, 7L, "Leite desnatado UHT");
        assertFoodIdAndNamePreserved(foods, 8L, "Proteína de soja texturizada");
        assertFoodIdAndNamePreserved(foods, 9L, "Feijão carioca cru");
        assertFoodIdAndNamePreserved(foods, 11L, "Arroz branco tipo 1 cru");
        assertFoodIdAndNamePreserved(foods, 22L, "Azeite de oliva extravirgem");

        assertThat(foods)
                .filteredOn(n -> n.get("id").asLong() == 8L)
                .singleElement()
                .satisfies(n -> assertThat(n.get("tacoCode").isNull()).isTrue());
    }

    private List<JsonNode> fetchAllFoods() throws Exception {
        String json = mockMvc.perform(get("/api/v1/foods"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readValue(json, new TypeReference<>() {});
    }

    @Test
    void shouldFilterPurchasableFoodsByCategoryAndSearchQuery() throws Exception {
        String json = mockMvc.perform(get("/api/v1/foods")
                        .param("category", "PROTEINA")
                        .param("q", "FRANGO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(3))))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        List<JsonNode> results = objectMapper.readValue(json, new TypeReference<>() {});
        assertThat(results).allSatisfy(node -> {
            assertThat(node.get("category").asText()).isEqualTo("PROTEINA");
            assertThat(node.get("name").asText().toLowerCase()).contains("frango");
        });
    }

    @Test
    void shouldSupportOptionalLimitInBestProteinValueRanking() throws Exception {
        String json = mockMvc.perform(get("/api/v1/foods/best-protein-value")
                        .param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        List<JsonNode> top5 = objectMapper.readValue(json, new TypeReference<>() {});
        for (int i = 0; i < top5.size() - 1; i++) {
            BigDecimal current = new BigDecimal(top5.get(i).get("proteinPerReal").asText());
            BigDecimal next = new BigDecimal(top5.get(i + 1).get("proteinPerReal").asText());
            assertThat(current).isGreaterThanOrEqualTo(next);
        }

    }

    @Test
    void shouldRejectNonPositiveLimitInBestProteinValueRanking() throws Exception {
        mockMvc.perform(get("/api/v1/foods/best-protein-value")
                        .param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void shouldSimulateBasketOverExpandedCatalogRespectingBudgetRestrictionsAndCustomPrice() throws Exception {
        List<String> excludedTags = List.of("lactose", "carne", "gluten");
        String foodsJson = mockMvc.perform(get("/api/v1/foods"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        List<JsonNode> catalog = objectMapper.readValue(foodsJson, new TypeReference<>() {});
        Set<Long> restrictedIds = catalog.stream()
                .filter(n -> {
                    for (JsonNode tag : n.get("restrictionTags")) {
                        if (excludedTags.contains(tag.asText())) {
                            return true;
                        }
                    }
                    return false;
                })
                .map(n -> n.get("id").asLong())
                .collect(Collectors.toSet());

        String payload = """
                {
                  "weeklyBudgetBrl": 150.00,
                  "goal": "HIPERTROFIA",
                  "dailyProteinTargetGrams": 120,
                  "excludedTags": ["lactose", "carne", "gluten"],
                  "customPricesBrl": { "3": 12.50 }
                }
                """;

        String responseJson = mockMvc.perform(post("/api/v1/planner/simulate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        JsonNode response = objectMapper.readTree(responseJson);

        assertThat(new BigDecimal(response.get("estimatedTotalBrl").asText()))
                .isLessThanOrEqualTo(new BigDecimal("150.00"));
        assertThat(new BigDecimal(response.get("remainingBudgetBrl").asText()))
                .isGreaterThanOrEqualTo(BigDecimal.ZERO);
        assertThat(response.get("shoppingList")).isNotEmpty();
        for (JsonNode item : response.get("shoppingList")) {
            assertThat(restrictedIds).doesNotContain(item.get("foodId").asLong());
            if (item.get("foodId").asLong() == 3L) {
                assertThat(new BigDecimal(item.get("unitPriceBrl").asText())).isEqualByComparingTo("12.50");
            }
        }
    }

    @Test
    void shouldExcludeNutritionalRestrictionTagsWhenListingFoodsCatalog() throws Exception {
        String json = mockMvc.perform(get("/api/v1/foods")
                        .param("excludedTags", "alto_sodio,alto_indice_glicemico"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        List<JsonNode> results = objectMapper.readValue(json, new TypeReference<>() {});
        assertThat(results)
                .extracting(n -> n.get("name").asText())
                .doesNotContain(
                        "Sardinha em lata drenada",
                        "Queijo muçarela fatiado",
                        "Arroz branco tipo 1 cru",
                        "Batata inglesa")
                .contains("Peito de frango sem pele", "Arroz integral cru", "Batata-doce");
    }

    @Test
    void shouldCombineCategoryQueryAndExcludedTagsWhenListingFoodsCatalog() throws Exception {
        String json = mockMvc.perform(get("/api/v1/foods")
                        .param("category", "CARBOIDRATO")
                        .param("q", "arroz")
                        .param("excludedTags", "alto_indice_glicemico")
                        .param("excludedTags", "gluten"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        List<JsonNode> results = objectMapper.readValue(json, new TypeReference<>() {});
        assertThat(results)
                .extracting(n -> n.get("name").asText())
                .containsExactly("Arroz integral cru");
    }

    private void assertFoodIdAndNamePreserved(List<JsonNode> foods, long expectedId, String expectedName) {
        assertThat(foods)
                .filteredOn(n -> n.get("id").asLong() == expectedId)
                .singleElement()
                .satisfies(n -> assertThat(n.get("name").asText()).isEqualTo(expectedName));
    }
}
