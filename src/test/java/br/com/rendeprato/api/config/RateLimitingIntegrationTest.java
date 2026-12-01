package br.com.rendeprato.api.config;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.rendeprato.api.flyer.ExtractedFlyerDraft;
import br.com.rendeprato.api.flyer.ExtractedFlyerDraft.ExtractedFlyerLine;
import br.com.rendeprato.api.flyer.FlyerExtractorClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "rendeprato.rate-limit.enabled=true",
        "rendeprato.rate-limit.window-seconds=60",
        "rendeprato.rate-limit.public-max-requests=3",
        "rendeprato.rate-limit.ai-max-requests=2"
})
class RateLimitingIntegrationTest {

    private static final byte[] VALID_JPEG = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private FlyerExtractorClient flyerExtractorClient;

    @Test
    void shouldEnforcePublicAndAiRateLimitsWith429ProblemDetail() throws Exception {
        String simulateBody = """
                {
                  "weeklyBudgetBrl": 120.00,
                  "goal": "HIPERTROFIA"
                }
                """;

        // 1. Rota publica (/api/v1/planner/simulate): 3 permitidas por IP, 4a bloqueada com 429 ProblemDetail
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/v1/planner/simulate")
                            .with(remoteAddr("198.51.100.10"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(simulateBody))
                    .andExpect(status().isOk())
                    .andExpect(header().string("X-RateLimit-Limit", "3"))
                    .andExpect(header().exists("X-RateLimit-Remaining"));
        }

        mockMvc.perform(post("/api/v1/planner/simulate")
                        .with(remoteAddr("198.51.100.10"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(simulateBody))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(header().string("X-RateLimit-Limit", "3"))
                .andExpect(header().string("X-RateLimit-Remaining", "0"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Limite de requisicoes excedido"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.detail").isNotEmpty())
                .andExpect(jsonPath("$.instance").value("/api/v1/planner/simulate"));

        // Outro IP continua liberado
        mockMvc.perform(post("/api/v1/planner/simulate")
                        .with(remoteAddr("198.51.100.20"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(simulateBody))
                .andExpect(status().isOk());

        // 2. Rota de IA (/api/v1/flyer/extract): 2 permitidas por usuario autenticado, 3a bloqueada com 429
        String tokenUserA = registerAndGetToken("rate.a@example.com");
        String tokenUserB = registerAndGetToken("rate.b@example.com");

        when(flyerExtractorClient.extract(any())).thenReturn(new ExtractedFlyerDraft(
                List.of(new ExtractedFlyerLine("Peito de frango", new BigDecimal("17.90"), "1 kg", null)),
                "gemini-3.8-flash"));
        MockMultipartFile validJpeg = new MockMultipartFile("file", "encarte.jpg", "image/jpeg", VALID_JPEG);

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(multipart("/api/v1/flyer/extract")
                            .file(validJpeg)
                            .header("Authorization", "Bearer " + tokenUserA))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(multipart("/api/v1/flyer/extract")
                        .file(validJpeg)
                        .header("Authorization", "Bearer " + tokenUserA))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.title").value("Limite de requisicoes excedido"));

        // Outro usuario autenticado ainda possui sua propria cota de IA
        mockMvc.perform(multipart("/api/v1/flyer/extract")
                        .file(validJpeg)
                        .header("Authorization", "Bearer " + tokenUserB))
                .andExpect(status().isOk());
    }

    private RequestPostProcessor remoteAddr(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }

    private String registerAndGetToken(String email) throws Exception {
        String registerPayload = """
                {
                  "name": "Usuario Rate",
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
