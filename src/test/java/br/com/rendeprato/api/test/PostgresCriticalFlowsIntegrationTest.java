package br.com.rendeprato.api.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class PostgresCriticalFlowsIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private FoodRepository foodRepository;

    @MockitoBean
    private RecipeGeneratorClient recipeGeneratorClient;

    @Test
    void shouldApplyAllFlywayMigrationsAndExecuteCriticalFlowsOnRealPostgres16() throws Exception {
        // 1. Confirma PostgreSQL 16 real e todas as migrations V1..V13 aplicadas
        String pgVersion = jdbcTemplate.queryForObject("SELECT version()", String.class);
        assertThat(pgVersion).contains("PostgreSQL 16");

        Integer appliedMigrations = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE success = true",
                Integer.class);
        assertThat(appliedMigrations).isGreaterThanOrEqualTo(13);

        // 2. Cadastro, login e constraint unica de e-mail (409 Conflict)
        String registerPayload = """
                {
                  "name": "Usuario Postgres",
                  "email": "pg.user@example.com",
                  "password": "Password123!"
                }
                """;
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated());

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "pg.user@example.com",
                                  "password": "Password123!"
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String token = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .get("accessToken").asText();

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isConflict());

        // 3. Query TACO e catalogo com LIKE ESCAPE '\\' no PostgreSQL real
        mockMvc.perform(get("/api/v1/taco").param("q", "frango"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.totalElements").value(org.hamcrest.Matchers.greaterThan(0)));

        mockMvc.perform(get("/api/v1/foods").param("q", "arroz"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThan(0)));

        // 4. Preco personalizado + Despensa + Simulacao no Postgres real
        FoodItem food = foodRepository.findByActiveTrueOrderByNameAsc().get(0);
        mockMvc.perform(put("/api/v1/users/me/food-prices")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "items": [ { "foodId": %d, "priceBrl": 19.50 } ] }
                                """.formatted(food.getId())))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/users/me/pantry")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "items": [ { "foodId": %d, "availableGrams": 300 } ] }
                                """.formatted(food.getId())))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/planner/simulate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "weeklyBudgetBrl": 160.00, "goal": "HIPERTROFIA" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pantryItemsUsed").isArray());
        String planBody = """
                {
                  "title": "Semana Postgres 16",
                  "goal": "HIPERTROFIA",
                  "weeklyBudgetBrl": 160.00,
                  "targetDailyProteinGrams": 120,
                  "items": [
                    { "foodId": %d, "quantity": 2 }
                  ]
                }
                """.formatted(food.getId());

        MvcResult planResult = mockMvc.perform(post("/api/v1/plans")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(planBody))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode planJson = objectMapper.readTree(planResult.getResponse().getContentAsString());
        long planId = planJson.get("id").asLong();
        long itemId = planJson.get("items").get(0).get("id").asLong();

        mockMvc.perform(patch("/api/v1/plans/{planId}/items/{itemId}", planId, itemId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "checked": true, "quantity": 3 }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkedItemsCount").value(1));

        when(recipeGeneratorClient.generate(any())).thenReturn(new GeneratedRecipeDraft(
                "Marmitas Postgres",
                "Resumo pratico no Postgres 16.",
                "Conservar refrigerado.",
                List.of(new GeneratedSection(
                        "Preparo Unico",
                        "Domingo",
                        45,
                        List.of(new GeneratedIngredient(food.getId(), "3 unidades")),
                        List.of("Preparar e armazenar."))),
                "gemini-3.8-flash"));

        mockMvc.perform(post("/api/v1/plans/{planId}/recipe", planId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cached").value(false));

        // Cache hit em V10 nao chama Gemini novamente
        mockMvc.perform(post("/api/v1/plans/{planId}/recipe", planId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cached").value(true));
        verify(recipeGeneratorClient, times(1)).generate(any());

        // Isolamento anti-IDOR: outro usuario recebe 404
        MvcResult userBResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Usuario B",
                                  "email": "pg.user.b@example.com",
                                  "password": "Password123!"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String tokenB = objectMapper.readTree(userBResult.getResponse().getContentAsString())
                .get("accessToken").asText();

        mockMvc.perform(get("/api/v1/plans/{planId}", planId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/plans/{planId}/share", planId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        MvcResult shareResult = mockMvc.perform(post("/api/v1/plans/{planId}/share", planId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        String shareToken = objectMapper.readTree(shareResult.getResponse().getContentAsString())
                .get("shareToken").asText();

        mockMvc.perform(get("/api/v1/shared/{shareToken}", shareToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Semana Postgres 16"))
                .andExpect(jsonPath("$.recipe.title").value("Marmitas Postgres"));

        mockMvc.perform(delete("/api/v1/plans/{planId}/share", planId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/shared/{shareToken}", shareToken))
                .andExpect(status().isNotFound());

        // 5. Billing V12: consulta assinatura FREE e garante bloqueio 403 em self-service activate-pro com default=false
        mockMvc.perform(get("/api/v1/billing/subscription")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tier").value("FREE"))
                .andExpect(jsonPath("$.usage.recipesUsed").value(1))
                .andExpect(jsonPath("$.usage.savedPlansUsed").value(1));

        mockMvc.perform(post("/api/v1/billing/subscription/activate-pro")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Acesso negado"));

        // 6. Gateway V13: schema criado e endpoints retornam 503 fail-closed sem ASAAS_API_KEY / ASAAS_WEBHOOK_TOKEN
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM payment_checkouts", Integer.class))
                .isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM payment_webhook_events", Integer.class))
                .isZero();

        mockMvc.perform(post("/api/v1/billing/checkout")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "billingCycle": "MONTHLY", "paymentMethod": "PIX" }
                                """))
                .andExpect(status().isServiceUnavailable());

        mockMvc.perform(post("/api/v1/billing/webhooks/asaas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isServiceUnavailable());
    }
}
