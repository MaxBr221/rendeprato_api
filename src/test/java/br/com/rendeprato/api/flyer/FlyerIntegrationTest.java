package br.com.rendeprato.api.flyer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.rendeprato.api.common.ServiceUnavailableException;
import br.com.rendeprato.api.flyer.ExtractedFlyerDraft.ExtractedFlyerLine;
import br.com.rendeprato.api.food.FoodItem;
import br.com.rendeprato.api.food.FoodRepository;
import com.fasterxml.jackson.databind.JsonNode;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FlyerIntegrationTest {

    private static final byte[] VALID_JPEG = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private FoodRepository foodRepository;

    @MockitoBean
    private FlyerExtractorClient flyerExtractorClient;

    @Test
    void shouldExtractFlyerValidateUploadHandleFailuresAndApplyPromotionInSimulation() throws Exception {
        MockMultipartFile validJpeg = new MockMultipartFile("file", "encarte.jpg", "image/jpeg", VALID_JPEG);

        // 1. Anonimo recebe 401 ProblemDetail
        mockMvc.perform(multipart("/api/v1/flyer/extract").file(validJpeg))
                .andExpect(status().isUnauthorized());

        String token = registerAndGetToken("flyer.user@example.com");

        // 2. Arquivo invalido retorna 422 ProblemDetail
        MockMultipartFile invalidTxt = new MockMultipartFile(
                "file", "encarte.txt", "text/plain", "texto".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/flyer/extract")
                        .file(invalidTxt)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.title").value("Regra de negocio nao atendida"));

        // 3. Falha do Gemini retorna 503 ProblemDetail
        when(flyerExtractorClient.extract(any()))
                .thenThrow(new ServiceUnavailableException("Chave Gemini nao configurada."));
        mockMvc.perform(multipart("/api/v1/flyer/extract")
                        .file(validJpeg)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.title").value("Servico temporariamente indisponivel"));

        // 4. Extracao valida retorna vinculo no catalogo e precos promocionais
        FoodItem targetFood = foodRepository.findByActiveTrueOrderByNameAsc().stream()
                .filter(f -> f.getName().toLowerCase().contains("frango"))
                .findFirst()
                .orElseThrow();

        doReturn(new ExtractedFlyerDraft(
                List.of(new ExtractedFlyerLine(
                        targetFood.getName() + " Oferta",
                        new BigDecimal("14.90"),
                        targetFood.getUnitLabel(),
                        targetFood.getId())),
                "gemini-3.8-flash")).when(flyerExtractorClient).extract(any());

        MvcResult extractResult = mockMvc.perform(multipart("/api/v1/flyer/extract")
                        .file(validJpeg)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modelName").value("gemini-3.8-flash"))
                .andExpect(jsonPath("$.items[0].suggestedFoodId").value(targetFood.getId()))
                .andExpect(jsonPath("$.items[0].confidence").value("HIGH"))
                .andExpect(jsonPath("$.suggestedPromotionalFoodIds[0]").value(targetFood.getId()))
                .andReturn();

        JsonNode extractJson = objectMapper.readTree(extractResult.getResponse().getContentAsString());
        assertThat(extractJson.get("suggestedCustomPricesBrl").get(String.valueOf(targetFood.getId())).decimalValue())
                .isEqualByComparingTo("14.90");

        // 5. Aplicacao na simulacao usando customPricesBrl + promotionalFoodIds
        String simBody = """
                {
                  "weeklyBudgetBrl": 140.00,
                  "goal": "HIPERTROFIA",
                  "dailyProteinTargetGrams": 120,
                  "customPricesBrl": { "%d": 14.90 },
                  "promotionalFoodIds": [ %d ]
                }
                """.formatted(targetFood.getId(), targetFood.getId());

        MvcResult simResult = mockMvc.perform(post("/api/v1/planner/simulate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(simBody))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode simJson = objectMapper.readTree(simResult.getResponse().getContentAsString());
        boolean foundPromoInBasket = false;
        for (JsonNode item : simJson.get("shoppingList")) {
            if (item.get("foodId").asLong() == targetFood.getId()) {
                assertThat(item.get("unitPriceBrl").decimalValue()).isEqualByComparingTo("14.90");
                foundPromoInBasket = true;
            }
        }
        assertThat(foundPromoInBasket).isTrue();
    }

    private String registerAndGetToken(String email) throws Exception {
        String registerPayload = """
                {
                  "name": "Usuario Encarte",
                  "email": "%s",
                  "password": "Password123!"
                }
                """.formatted(email);
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }
}
