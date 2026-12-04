package br.com.rendeprato.api.billing;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.rendeprato.api.common.ServiceUnavailableException;
import br.com.rendeprato.api.flyer.ExtractedFlyerDraft;
import br.com.rendeprato.api.flyer.ExtractedFlyerDraft.ExtractedFlyerLine;
import br.com.rendeprato.api.flyer.FlyerExtractorClient;
import br.com.rendeprato.api.food.FoodItem;
import br.com.rendeprato.api.food.FoodRepository;
import br.com.rendeprato.api.recipe.GeneratedRecipeDraft;
import br.com.rendeprato.api.recipe.GeneratedRecipeDraft.GeneratedIngredient;
import br.com.rendeprato.api.recipe.GeneratedRecipeDraft.GeneratedSection;
import br.com.rendeprato.api.recipe.RecipeGeneratorClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "rendeprato.billing.free-recipes-per-month=2",
        "rendeprato.billing.free-flyer-extractions-per-month=2",
        "rendeprato.billing.free-saved-plans-per-month=2",
        "rendeprato.billing.allow-self-service-pro-activation=true"
})
class BillingIntegrationTest {

    private static final byte[] VALID_JPEG = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private FoodRepository foodRepository;

    @MockitoBean
    private FlyerExtractorClient flyerExtractorClient;

    @MockitoBean
    private RecipeGeneratorClient recipeGeneratorClient;

    @Test
    void shouldEnforceFreeQuotaWith402NotConsumeOnCache422Or503AndUnlockWithPro() throws Exception {
        // 1. Anonimo recebe 401
        mockMvc.perform(get("/api/v1/billing/subscription")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/billing/subscription/activate-pro")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/billing/subscription/cancel")).andExpect(status().isUnauthorized());

        String token = registerAndGetToken("billing.user@example.com");

        // 2. Estado inicial: FREE ativo, consumo 0 em todos os recursos
        mockMvc.perform(get("/api/v1/billing/subscription")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tier").value("FREE"))
                .andExpect(jsonPath("$.effectiveTier").value("FREE"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.inGracePeriod").value(false))
                .andExpect(jsonPath("$.currentYearMonth").isNotEmpty())
                .andExpect(jsonPath("$.usage.recipesUsed").value(0))
                .andExpect(jsonPath("$.usage.recipesLimit").value(2))
                .andExpect(jsonPath("$.usage.flyerExtractionsUsed").value(0))
                .andExpect(jsonPath("$.usage.flyerExtractionsLimit").value(2))
                .andExpect(jsonPath("$.usage.savedPlansUsed").value(0))
                .andExpect(jsonPath("$.usage.savedPlansLimit").value(2));

        // 3. Validacao 422 e falha 503 em flyer NAO consomem cota
        MockMultipartFile invalidTxt = new MockMultipartFile(
                "file", "encarte.txt", "text/plain", "invalido".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/flyer/extract")
                        .file(invalidTxt)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());

        MockMultipartFile validJpeg = new MockMultipartFile("file", "encarte.jpg", "image/jpeg", VALID_JPEG);
        doThrow(new ServiceUnavailableException("Gemini indisponivel.")).when(flyerExtractorClient).extract(any());
        mockMvc.perform(multipart("/api/v1/flyer/extract")
                        .file(validJpeg)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isServiceUnavailable());

        // 2 extracoes validas esgotam a cota FREE (2/2), 3a retorna 402 ProblemDetail
        doReturn(new ExtractedFlyerDraft(
                List.of(new ExtractedFlyerLine("Frango", new BigDecimal("17.90"), "1 kg", null)),
                "gemini-3.8-flash")).when(flyerExtractorClient).extract(any());

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(multipart("/api/v1/flyer/extract")
                            .file(validJpeg)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(multipart("/api/v1/flyer/extract")
                        .file(validJpeg)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isPaymentRequired())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(402))
                .andExpect(jsonPath("$.title").value("Cota do plano gratuito excedida"))
                .andExpect(jsonPath("$.detail").isNotEmpty())
                .andExpect(jsonPath("$.code").value("QUOTA_EXCEEDED"))
                .andExpect(jsonPath("$.resource").value("FLYER_EXTRACTION"))
                .andExpect(jsonPath("$.used").value(2))
                .andExpect(jsonPath("$.limit").value(2))
                .andExpect(jsonPath("$.effectiveTier").value("FREE"));

        // 4. Planos salvos: 2 permitidos, 3o retorna 402
        FoodItem food = foodRepository.findByActiveTrueOrderByNameAsc().get(0);
        String planPayload = """
                {
                  "title": "Semana Cota",
                  "goal": "HIPERTROFIA",
                  "weeklyBudgetBrl": 140.00,
                  "targetDailyProteinGrams": 120,
                  "items": [ { "foodId": %d, "quantity": 2 } ]
                }
                """.formatted(food.getId());

        MvcResult p1 = mockMvc.perform(post("/api/v1/plans")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(planPayload))
                .andExpect(status().isCreated())
                .andReturn();
        long planId = objectMapper.readTree(p1.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/v1/plans/{planId}/duplicate", planId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/plans")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(planPayload))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.resource").value("SAVED_PLAN"))
                .andExpect(jsonPath("$.effectiveTier").value("FREE"));

        // 5. Receitas: falha 503 nao consome; gera 2x; cache hit GET/POST passa; 3a forceRegenerate retorna 402
        doThrow(new ServiceUnavailableException("Gemini recipe indisponivel."))
                .when(recipeGeneratorClient).generate(any());
        mockMvc.perform(post("/api/v1/plans/{planId}/recipe", planId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isServiceUnavailable());

        doReturn(new GeneratedRecipeDraft(
                "Marmitas Cota",
                "Resumo",
                "Congelar",
                List.of(new GeneratedSection(
                        "Bloco 1",
                        "Domingo",
                        30,
                        List.of(new GeneratedIngredient(food.getId(), "2 un.")),
                        List.of("Preparar"))),
                "gemini-3.8-flash")).when(recipeGeneratorClient).generate(any());

        mockMvc.perform(post("/api/v1/plans/{planId}/recipe", planId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cached").value(false));

        // Cache hit POST nao consome cota
        mockMvc.perform(post("/api/v1/plans/{planId}/recipe", planId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cached").value(true));

        // 2a geracao (outro modo) consome 2/2
        mockMvc.perform(post("/api/v1/plans/{planId}/recipe", planId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "mode": "CARDAPIO_7_DIAS" }
                                """))
                .andExpect(status().isOk());

        // GET cached continua liberado mesmo com cota 2/2 esgotada
        mockMvc.perform(get("/api/v1/plans/{planId}/recipe", planId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cached").value(true));

        // 3a geracao bloqueada com 402
        mockMvc.perform(post("/api/v1/plans/{planId}/recipe", planId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "forceRegenerate": true }
                                """))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.resource").value("RECIPE_GENERATION"))
                .andExpect(jsonPath("$.effectiveTier").value("FREE"));

        // 6. Validacao 400 para cycleDays invalido; upgrade PRO libera; cancel retorna ao FREE (402)
        mockMvc.perform(post("/api/v1/billing/subscription/activate-pro")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "cycleDays": 0 }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Erro de validacao"));

        mockMvc.perform(post("/api/v1/billing/subscription/activate-pro")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "cycleDays": 30 }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tier").value("PRO"))
                .andExpect(jsonPath("$.effectiveTier").value("PRO"));

        mockMvc.perform(multipart("/api/v1/flyer/extract")
                        .file(validJpeg)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/billing/subscription/cancel")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tier").value("FREE"))
                .andExpect(jsonPath("$.status").value("CANCELED"));

        mockMvc.perform(multipart("/api/v1/flyer/extract")
                        .file(validJpeg)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isPaymentRequired());
    }

    private String registerAndGetToken(String email) throws Exception {
        String payload = """
                {
                  "name": "Usuario Billing",
                  "email": "%s",
                  "password": "Password123!"
                }
                """.formatted(email);
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }
}
