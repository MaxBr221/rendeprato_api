package br.com.rendeprato.api.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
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
class AuthAndProfileIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Test
    void shouldReturnUnauthorizedProblemDetailWhenAccessingProfileWithoutToken() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Nao autenticado"));
    }

    @Test
    void shouldReturnUnauthorizedProblemDetailWhenTokenIsInvalid() throws Exception {
        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer token-invalido"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Nao autenticado"));
    }

    @Test
    void shouldRegisterUserAndAllowReadingAndUpdatingProfileWithBearerToken() throws Exception {
        String registerPayload = """
                {
                  "name": "Maria Silva",
                  "email": "Maria.Silva@Example.com",
                  "password": "SenhaForte123"
                }
                """;

        String registerJson = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.expiresInSeconds").isNumber())
                .andExpect(jsonPath("$.user.email").value("maria.silva@example.com"))
                .andExpect(jsonPath("$.user.role").value("USER"))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        String accessToken = objectMapper.readTree(registerJson).get("accessToken").asText();

        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Maria Silva"))
                .andExpect(jsonPath("$.email").value("maria.silva@example.com"));

        String updatePayload = """
                {
                  "name": "Maria Clara Silva",
                  "defaultWeeklyBudgetBrl": 160.00,
                  "defaultGoal": "EMAGRECIMENTO",
                  "defaultDailyProteinTargetGrams": 110,
                  "defaultExcludedTags": ["Lactose", "alto_sodio"]
                }
                """;

        mockMvc.perform(put("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Maria Clara Silva"))
                .andExpect(jsonPath("$.defaultWeeklyBudgetBrl").value(160.00))
                .andExpect(jsonPath("$.defaultGoal").value("EMAGRECIMENTO"))
                .andExpect(jsonPath("$.defaultDailyProteinTargetGrams").value(110))
                .andExpect(jsonPath("$.defaultExcludedTags", containsInAnyOrder("lactose", "alto_sodio")));

        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Maria Clara Silva"))
                .andExpect(jsonPath("$.defaultWeeklyBudgetBrl").value(160.00))
                .andExpect(jsonPath("$.defaultGoal").value("EMAGRECIMENTO"))
                .andExpect(jsonPath("$.defaultDailyProteinTargetGrams").value(110))
                .andExpect(jsonPath("$.defaultExcludedTags", containsInAnyOrder("lactose", "alto_sodio")));
    }

    @Test
    void shouldRejectDuplicateEmailRegistrationWithConflictProblemDetail() throws Exception {
        String first = """
                {
                  "name": "Joao Primeiro",
                  "email": "duplicado@example.com",
                  "password": "SenhaForte123"
                }
                """;
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(first))
                .andExpect(status().isCreated());

        String second = """
                {
                  "name": "Joao Segundo",
                  "email": "DUPLICADO@example.com",
                  "password": "OutraSenha123"
                }
                """;
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(second))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").value("Conflito de cadastro"));
    }

    @Test
    void shouldRejectShortPasswordOnRegistration() throws Exception {
        String payload = """
                {
                  "name": "Ana Curta",
                  "email": "ana.curta@example.com",
                  "password": "123"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Erro de validacao"));
    }

    @Test
    void shouldLoginWithCaseInsensitiveEmailAndRejectInvalidPassword() throws Exception {
        String registerPayload = """
                {
                  "name": "Carlos Login",
                  "email": "carlos.login@example.com",
                  "password": "MinhaSenhaSegura1"
                }
                """;
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated());

        String validLogin = """
                {
                  "email": "CARLOS.LOGIN@example.com",
                  "password": "MinhaSenhaSegura1"
                }
                """;
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validLogin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty());

        String wrongPassword = """
                {
                  "email": "carlos.login@example.com",
                  "password": "SenhaErrada999"
                }
                """;
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(wrongPassword))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Nao autenticado"));
    }

    @Test
    void shouldRotateRefreshTokenAndRevokeSessionOnReuseOrLogout() throws Exception {
        String registerPayload = """
                {
                  "name": "Paula Sessao",
                  "email": "paula.sessao@example.com",
                  "password": "SenhaSegura123"
                }
                """;
        String regJson = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        String refresh1 = objectMapper.readTree(regJson).get("refreshToken").asText();

        String refreshJson = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh1 + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        JsonNode rotatedNode = objectMapper.readTree(refreshJson);
        String refresh2 = rotatedNode.get("refreshToken").asText();
        assertThat(refresh2).isNotEqualTo(refresh1);

        // Reutilizar token antigo já rotacionado deve falhar com 401 e revogar todos os tokens ativos do usuario
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh1 + "\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh2 + "\"}"))
                .andExpect(status().isUnauthorized());

        // Novo login seguido de logout explicito deve revogar o novo refresh token
        String loginJson = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"paula.sessao@example.com\",\"password\":\"SenhaSegura123\"}"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        String refresh3 = objectMapper.readTree(loginJson).get("refreshToken").asText();

        mockMvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh3 + "\"}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh3 + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldKeepActuatorHealthAndOpenApiDocsPublicWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.type").value("http"));

        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void shouldRejectExpiredUnknownRefreshTokensAndUnknownEmailWithProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nao.existe@example.com\",\"password\":\"SenhaForte123\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Nao autenticado"));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"token-inexistente\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Nao autenticado"));

        String registerPayload = """
                {
                  "name": "Bruno Expirado",
                  "email": "bruno.expirado@example.com",
                  "password": "SenhaForte123"
                }
                """;
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated());

        UserAccount user = userAccountRepository.findByEmail("bruno.expirado@example.com").orElseThrow();
        String rawExpiredToken = jwtTokenService.generateOpaqueRefreshToken();
        String expiredHash = jwtTokenService.hashRefreshToken(rawExpiredToken);
        refreshTokenRepository.saveAndFlush(new RefreshToken(
                user,
                expiredHash,
                OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(5)
        ));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + rawExpiredToken + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Nao autenticado"));

        RefreshToken persisted = refreshTokenRepository.findByTokenHash(expiredHash).orElseThrow();
        assertThat(persisted.isRevoked()).isTrue();
    }

    @Test
    void shouldRejectInvalidProfileUpdateWithValidationProblemDetail() throws Exception {
        String registerPayload = """
                {
                  "name": "Lucas Validacao",
                  "email": "lucas.validacao@example.com",
                  "password": "SenhaForte123"
                }
                """;
        String regJson = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        String accessToken = objectMapper.readTree(regJson).get("accessToken").asText();

        String invalidUpdatePayload = """
                {
                  "name": " ",
                  "defaultWeeklyBudgetBrl": 10.00,
                  "defaultDailyProteinTargetGrams": 15
                }
                """;

        mockMvc.perform(put("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidUpdatePayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Erro de validacao"));

        List<String> tooManyTags = java.util.stream.IntStream.rangeClosed(1, 21)
                .mapToObj(i -> "\"tag_" + i + "\"")
                .toList();
        String overflowTagsPayload = """
                {
                  "name": "Lucas Validacao",
                  "defaultExcludedTags": [%s]
                }
                """.formatted(String.join(",", tooManyTags));

        mockMvc.perform(put("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(overflowTagsPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Erro de validacao"));

        mockMvc.perform(put("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Lucas\",\"defaultGoal\":\"OBJETIVO_INEXISTENTE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Erro de validacao"));
    }
}
