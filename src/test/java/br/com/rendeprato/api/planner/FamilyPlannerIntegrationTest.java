package br.com.rendeprato.api.planner;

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
class FamilyPlannerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldSimulateFamilyPlanAndRejectMismatchedHouseholdSize() throws Exception {
        String familyPayload = """
                {
                  "weeklyBudgetBrl": 320.00,
                  "goal": "ECONOMIA_SAUDAVEL",
                  "householdProfiles": [
                    { "label": "Adulto 1", "goal": "HIPERTROFIA", "dailyProteinTargetGrams": 120, "excludedTags": ["peixe"] },
                    { "label": "Adulto 2", "goal": "EMAGRECIMENTO", "dailyProteinTargetGrams": 80, "excludedTags": ["lactose"] },
                    { "label": "Filho", "goal": "ECONOMIA_SAUDAVEL", "dailyProteinTargetGrams": 60, "excludedTags": [] }
                  ]
                }
                """;

        mockMvc.perform(post("/api/v1/planner/simulate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(familyPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.householdSize").value(3))
                .andExpect(jsonPath("$.targetDailyProteinGrams").value(260))
                .andExpect(jsonPath("$.perPersonDailyProteinGrams").isNumber())
                .andExpect(jsonPath("$.perPersonWeeklyCostBrl").isNumber());

        String mismatchPayload = """
                {
                  "weeklyBudgetBrl": 200.00,
                  "goal": "ECONOMIA_SAUDAVEL",
                  "householdSize": 4,
                  "householdProfiles": [
                    { "label": "Adulto 1", "dailyProteinTargetGrams": 100 },
                    { "label": "Adulto 2", "dailyProteinTargetGrams": 90 }
                  ]
                }
                """;

        mockMvc.perform(post("/api/v1/planner/simulate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mismatchPayload))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.title").value("Regra de negocio nao atendida"));

        String invalidSizePayload = """
                {
                  "weeklyBudgetBrl": 200.00,
                  "goal": "ECONOMIA_SAUDAVEL",
                  "householdSize": 11
                }
                """;

        mockMvc.perform(post("/api/v1/planner/simulate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidSizePayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Erro de validacao"));
    }
}
