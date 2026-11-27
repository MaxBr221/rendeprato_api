package br.com.rendeprato.api.planner;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
class PlannerControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldListSeededFoodsFromFlywayMigrations() throws Exception {
        mockMvc.perform(get("/api/v1/foods"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThan(15))));
    }

    @Test
    void shouldSimulateWeeklyBasketWithRealSeededFoods() throws Exception {
        String payload = """
                {
                  "weeklyBudgetBrl": 130.00,
                  "goal": "HIPERTROFIA",
                  "dailyProteinTargetGrams": 120,
                  "excludedTags": ["lactose"]
                }
                """;

        mockMvc.perform(post("/api/v1/planner/simulate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.goal").value("HIPERTROFIA"))
                .andExpect(jsonPath("$.shoppingList", hasSize(greaterThan(3))))
                .andExpect(jsonPath("$.estimatedTotalBrl").isNumber())
                .andExpect(jsonPath("$.estimatedDailyProteinGrams").isNumber());
    }

    @Test
    void shouldReturnBadRequestWhenBudgetBelowMinimum() throws Exception {
        String payload = """
                {
                  "weeklyBudgetBrl": 10.00,
                  "goal": "ECONOMIA_SAUDAVEL"
                }
                """;

        mockMvc.perform(post("/api/v1/planner/simulate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Erro de validacao"));
    }

    @Test
    void shouldSimulateBasketExcludingNutritionalRestrictionTagsAndEmitEducationalWarning() throws Exception {
        String payload = """
                {
                  "weeklyBudgetBrl": 140.00,
                  "goal": "ECONOMIA_SAUDAVEL",
                  "dailyProteinTargetGrams": 90,
                  "excludedTags": ["carne", "peixe", "ovo", "lactose", "gluten", "alto_sodio", "alto_indice_glicemico", "acucar_adicionado"]
                }
                """;

        mockMvc.perform(post("/api/v1/planner/simulate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shoppingList[*].name", hasItem("Proteína de soja texturizada")))
                .andExpect(jsonPath("$.shoppingList[*].name", not(hasItems(
                        "Peito de frango sem pele",
                        "Sardinha em lata drenada",
                        "Ovo de galinha inteiro",
                        "Queijo muçarela fatiado",
                        "Aveia em flocos",
                        "Arroz branco tipo 1 cru"))))
                .andExpect(jsonPath("$.notes", hasItem(containsString("restricoes combinadas"))));
    }
}
