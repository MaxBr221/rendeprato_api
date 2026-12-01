package br.com.rendeprato.api.plan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.rendeprato.api.food.FoodItem;
import br.com.rendeprato.api.food.FoodRepository;
import br.com.rendeprato.api.recipe.GeneratedRecipeDraft;
import br.com.rendeprato.api.recipe.GeneratedRecipeDraft.GeneratedIngredient;
import br.com.rendeprato.api.recipe.GeneratedRecipeDraft.GeneratedSection;
import br.com.rendeprato.api.recipe.RecipeGeneratorClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WeeklyPlanShareAndExportIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private FoodRepository foodRepository;

    @MockitoBean
    private RecipeGeneratorClient recipeGeneratorClient;

    @Test
    void shouldSharePubliclyWithoutPiiExportWhatsAppAndPdfAndRevokeShare() throws Exception {
        // 1. Anonimo bloqueado nos endpoints privados de compartilhamento/exportacao
        mockMvc.perform(post("/api/v1/plans/1/share")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/plans/1/share")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/plans/1/export/whatsapp")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/plans/1/export/pdf")).andExpect(status().isUnauthorized());

        String tokenUserA = registerAndGetToken("share.a@example.com");
        String tokenUserB = registerAndGetToken("share.b@example.com");

        FoodItem food = foodRepository.findByActiveTrueOrderByNameAsc().get(0);
        String createPlanBody = """
                {
                  "title": "Semana Compartilhada",
                  "goal": "HIPERTROFIA",
                  "weeklyBudgetBrl": 150.00,
                  "targetDailyProteinGrams": 120,
                  "items": [
                    { "foodId": %d, "quantity": 2 }
                  ]
                }
                """.formatted(food.getId());

        MvcResult createResult = mockMvc.perform(post("/api/v1/plans")
                        .header("Authorization", "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPlanBody))
                .andExpect(status().isCreated())
                .andReturn();
        long planId = objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asLong();

        when(recipeGeneratorClient.generate(any())).thenReturn(new GeneratedRecipeDraft(
                "Roteiro Pratico da Semana",
                "Preparo rapido em lote.",
                "Conservar refrigerado.",
                List.of(new GeneratedSection(
                        "Preparo Base",
                        "Domingo",
                        40,
                        List.of(new GeneratedIngredient(food.getId(), "2 unidades")),
                        List.of("Preparar e porcionar."))),
                "gemini-3.8-flash"));

        mockMvc.perform(post("/api/v1/plans/{planId}/recipe", planId)
                        .header("Authorization", "Bearer " + tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());

        // 2. User B nao pode compartilhar nem exportar plano do User A (404)
        mockMvc.perform(post("/api/v1/plans/{planId}/share", planId)
                        .header("Authorization", "Bearer " + tokenUserB))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/plans/{planId}/share", planId)
                        .header("Authorization", "Bearer " + tokenUserB))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/plans/{planId}/export/whatsapp", planId)
                        .header("Authorization", "Bearer " + tokenUserB))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/plans/{planId}/export/pdf", planId)
                        .header("Authorization", "Bearer " + tokenUserB))
                .andExpect(status().isNotFound());

        // 3. User A gera link compartilhavel (idempotente) e consulta publicamente sem JWT nem PII
        MvcResult shareResult = mockMvc.perform(post("/api/v1/plans/{planId}/share", planId)
                        .header("Authorization", "Bearer " + tokenUserA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shareToken").isNotEmpty())
                .andExpect(jsonPath("$.headline").isNotEmpty())
                .andReturn();
        String shareToken = objectMapper.readTree(shareResult.getResponse().getContentAsString())
                .get("shareToken").asText();

        mockMvc.perform(post("/api/v1/plans/{planId}/share", planId)
                        .header("Authorization", "Bearer " + tokenUserA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shareToken").value(shareToken));

        MvcResult publicResult = mockMvc.perform(get("/api/v1/shared/{shareToken}", shareToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Semana Compartilhada"))
                .andExpect(jsonPath("$.recipe.title").value("Roteiro Pratico da Semana"))
                .andExpect(jsonPath("$.notes[0]").exists())
                .andReturn();
        String publicBody = publicResult.getResponse().getContentAsString();
        assertThat(publicBody)
                .doesNotContain("share.a@example.com")
                .doesNotContain("Usuario Share")
                .doesNotContain("userId");

        // 4. Exportacao WhatsApp e PDF
        mockMvc.perform(get("/api/v1/plans/{planId}/export/whatsapp", planId)
                        .header("Authorization", "Bearer " + tokenUserA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value(org.hamcrest.Matchers.containsString("[")))
                .andExpect(jsonPath("$.text").value(org.hamcrest.Matchers.containsString("Roteiro Pratico da Semana")))
                .andExpect(jsonPath("$.text").value(org.hamcrest.Matchers.containsString("nutricionista")));

        MvcResult pdfResult = mockMvc.perform(get("/api/v1/plans/{planId}/export/pdf", planId)
                        .header("Authorization", "Bearer " + tokenUserA))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn();
        String pdfText = new String(pdfResult.getResponse().getContentAsByteArray(), StandardCharsets.ISO_8859_1);
        assertThat(pdfText).startsWith("%PDF-1.4").contains("%%EOF");

        // 5. Revogacao do compartilhamento remove acesso publico (404)
        mockMvc.perform(delete("/api/v1/plans/{planId}/share", planId)
                        .header("Authorization", "Bearer " + tokenUserA))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/shared/{shareToken}", shareToken))
                .andExpect(status().isNotFound());
    }

    private String registerAndGetToken(String email) throws Exception {
        String registerPayload = """
                {
                  "name": "Usuario Share",
                  "email": "%s",
                  "password": "Password123!"
                }
                """.formatted(email);
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }
}
