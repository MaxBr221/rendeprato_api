package br.com.rendeprato.api.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.rendeprato.api.billing.PaymentGatewayClient.GatewayCheckoutResult;
import br.com.rendeprato.api.common.ServiceUnavailableException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "rendeprato.billing.gateway.webhook-token=test-asaas-webhook-secret",
        "rendeprato.billing.allow-self-service-pro-activation=false"
})
class PaymentGatewayIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private PaymentGatewayClient paymentGatewayClient;

    @Test
    void shouldCreateCheckoutAuthenticateWebhookProcessIdempotentlyAndTransitionSubscriptionLifecycle() throws Exception {
        // 1. Anonimo recebe 401 no checkout e 401 em webhook mesmo com body invalido {}
        mockMvc.perform(post("/api/v1/billing/checkout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "billingCycle": "MONTHLY", "paymentMethod": "PIX" }
                                """))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/billing/webhooks/asaas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        String token = registerAndGetToken("gateway.user@example.com");

        // 2. Validacao 400 de cpfCnpj invalido e propagacao 503 de falha do gateway
        mockMvc.perform(post("/api/v1/billing/checkout")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "billingCycle": "MONTHLY", "paymentMethod": "PIX", "cpfCnpj": "123" }
                                """))
                .andExpect(status().isBadRequest());

        doThrow(new ServiceUnavailableException("Gateway indisponivel."))
                .when(paymentGatewayClient).createSubscriptionCheckout(any());
        mockMvc.perform(post("/api/v1/billing/checkout")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "billingCycle": "MONTHLY", "paymentMethod": "PIX" }
                                """))
                .andExpect(status().isServiceUnavailable());

        // 3. Cria checkout PIX MONTHLY (R$ 19.90) e checkout Cartao ANNUAL (R$ 149.00)
        doReturn(new GatewayCheckoutResult(
                "ASAAS",
                "sub_int_1",
                "pay_int_1",
                "https://sandbox.asaas.com/i/pay_int_1",
                "000201PIXINT1",
                "BASE64QRINT1")).when(paymentGatewayClient).createSubscriptionCheckout(any());

        MvcResult checkoutResult = mockMvc.perform(post("/api/v1/billing/checkout")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "billingCycle": "MONTHLY", "paymentMethod": "PIX", "cpfCnpj": "" }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.provider").value("ASAAS"))
                .andExpect(jsonPath("$.billingCycle").value("MONTHLY"))
                .andExpect(jsonPath("$.paymentMethod").value("PIX"))
                .andExpect(jsonPath("$.amountBrl").value(19.90))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.pixCopyPaste").value("000201PIXINT1"))
                .andReturn();
        JsonNode checkoutJson = objectMapper.readTree(checkoutResult.getResponse().getContentAsString());
        String paymentId = checkoutJson.get("externalPaymentId").asText();
        String subscriptionId = checkoutJson.get("externalSubscriptionId").asText();

        doReturn(new GatewayCheckoutResult(
                "ASAAS",
                "sub_int_annual",
                "pay_int_annual",
                "https://sandbox.asaas.com/i/pay_int_annual",
                null,
                null)).when(paymentGatewayClient).createSubscriptionCheckout(any());

        mockMvc.perform(post("/api/v1/billing/checkout")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "billingCycle": "ANNUAL", "paymentMethod": "CREDIT_CARD" }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.billingCycle").value("ANNUAL"))
                .andExpect(jsonPath("$.paymentMethod").value("CREDIT_CARD"))
                .andExpect(jsonPath("$.amountBrl").value(149.00))
                .andExpect(jsonPath("$.pixCopyPaste").isEmpty());

        // 4. Webhook autenticado com body invalido retorna 400 ProblemDetail; token invalido retorna 401
        mockMvc.perform(post("/api/v1/billing/webhooks/asaas")
                        .header("asaas-access-token", "test-asaas-webhook-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        String confirmWebhookPayload = """
                {
                  "id": "evt_int_confirm_1",
                  "event": "PAYMENT_CONFIRMED",
                  "payment": {
                    "id": "%s",
                    "subscription": "%s",
                    "value": 19.90,
                    "status": "CONFIRMED"
                  }
                }
                """.formatted(paymentId, subscriptionId);

        mockMvc.perform(post("/api/v1/billing/webhooks/asaas")
                        .header("asaas-access-token", "invalid-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(confirmWebhookPayload))
                .andExpect(status().isUnauthorized());

        // 5. Webhook PAYMENT_CONFIRMED valido ativa PRO; PAYMENT_RECEIVED no mesmo paymentId nao duplica ciclo
        mockMvc.perform(post("/api/v1/billing/webhooks/asaas")
                        .header("asaas-access-token", "test-asaas-webhook-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(confirmWebhookPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alreadyProcessed").value(false))
                .andExpect(jsonPath("$.outcome").value("PRO_ACTIVATED"));

        MvcResult firstSubState = mockMvc.perform(get("/api/v1/billing/subscription")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tier").value("PRO"))
                .andExpect(jsonPath("$.effectiveTier").value("PRO"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn();
        String firstPeriodEnd = objectMapper.readTree(firstSubState.getResponse().getContentAsString())
                .get("currentPeriodEnd").asText();

        // Mesmo eventId -> alreadyProcessed=true
        mockMvc.perform(post("/api/v1/billing/webhooks/asaas")
                        .header("asaas-access-token", "test-asaas-webhook-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(confirmWebhookPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alreadyProcessed").value(true))
                .andExpect(jsonPath("$.outcome").value("PRO_ACTIVATED"));

        // EventId distinto PAYMENT_RECEIVED sobre mesmo paymentId -> ALREADY_CONFIRMED_FOR_PAYMENT sem reestender
        mockMvc.perform(post("/api/v1/billing/webhooks/asaas")
                        .header("asaas-access-token", "test-asaas-webhook-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "id": "evt_int_received_1",
                                  "event": "PAYMENT_RECEIVED",
                                  "payment": {
                                    "id": "%s",
                                    "subscription": "%s",
                                    "value": 19.90,
                                    "status": "RECEIVED"
                                  }
                                }
                                """.formatted(paymentId, subscriptionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alreadyProcessed").value(false))
                .andExpect(jsonPath("$.outcome").value("ALREADY_CONFIRMED_FOR_PAYMENT"));

        MvcResult secondSubState = mockMvc.perform(get("/api/v1/billing/subscription")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        String secondPeriodEnd = objectMapper.readTree(secondSubState.getResponse().getContentAsString())
                .get("currentPeriodEnd").asText();
        assertThat(secondPeriodEnd).isEqualTo(firstPeriodEnd);

        // 6. Webhook PAYMENT_OVERDUE coloca em carencia (PAST_DUE + effectiveTier PRO)
        mockMvc.perform(post("/api/v1/billing/webhooks/asaas")
                        .header("asaas-access-token", "test-asaas-webhook-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "id": "evt_int_overdue_1",
                                  "event": "PAYMENT_OVERDUE",
                                  "payment": { "id": "%s", "subscription": "%s", "value": 19.90, "status": "OVERDUE" }
                                }
                                """.formatted(paymentId, subscriptionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("MARKED_PAST_DUE"));

        mockMvc.perform(get("/api/v1/billing/subscription")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAST_DUE"))
                .andExpect(jsonPath("$.inGracePeriod").value(true))
                .andExpect(jsonPath("$.effectiveTier").value("PRO"));

        // 7. Webhook SUBSCRIPTION_DELETED cancela assinatura devolvendo usuario ao FREE
        mockMvc.perform(post("/api/v1/billing/webhooks/asaas")
                        .header("asaas-access-token", "test-asaas-webhook-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "id": "evt_int_cancel_1",
                                  "event": "SUBSCRIPTION_DELETED",
                                  "subscription": { "id": "%s", "status": "INACTIVE" }
                                }
                                """.formatted(subscriptionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("SUBSCRIPTION_CANCELED"));

        // 8. PAYMENT_OVERDUE tardio apos cancelamento nao reabre carencia
        mockMvc.perform(post("/api/v1/billing/webhooks/asaas")
                        .header("asaas-access-token", "test-asaas-webhook-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "id": "evt_int_overdue_late",
                                  "event": "PAYMENT_OVERDUE",
                                  "payment": { "id": "pay_int_annual", "subscription": "sub_int_annual", "value": 149.00, "status": "OVERDUE" }
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("IGNORED_SUBSCRIPTION_STATE"));

        mockMvc.perform(get("/api/v1/billing/subscription")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tier").value("FREE"))
                .andExpect(jsonPath("$.effectiveTier").value("FREE"))
                .andExpect(jsonPath("$.status").value("CANCELED"));
    }

    private String registerAndGetToken(String email) throws Exception {
        String payload = """
                {
                  "name": "Usuario Gateway",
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
