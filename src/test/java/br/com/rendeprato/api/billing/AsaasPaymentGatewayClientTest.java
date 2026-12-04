package br.com.rendeprato.api.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import br.com.rendeprato.api.billing.PaymentGatewayClient.CreateCheckoutCommand;
import br.com.rendeprato.api.billing.PaymentGatewayClient.GatewayCheckoutResult;
import br.com.rendeprato.api.common.ServiceUnavailableException;
import br.com.rendeprato.api.config.PaymentGatewayProperties;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class AsaasPaymentGatewayClientTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-03T12:00:00Z"), ZoneOffset.UTC);

    @Test
    void shouldFailWithServiceUnavailableWhenApiKeyMissing() {
        PaymentGatewayProperties props = new PaymentGatewayProperties(
                "ASAAS", "https://api-sandbox.asaas.com/v3/", "", "wh-sec", 5);
        AsaasPaymentGatewayClient client = new AsaasPaymentGatewayClient(
                props, RestClient.builder().build(), FIXED_CLOCK);

        CreateCheckoutCommand cmd = new CreateCheckoutCommand(
                1L, "Marina", "marina@example.com", null,
                BillingCycle.MONTHLY, PaymentMethod.PIX, new BigDecimal("19.90"));

        assertThatThrownBy(() -> client.createSubscriptionCheckout(cmd))
                .isInstanceOf(ServiceUnavailableException.class)
                .hasMessageContaining("ASAAS_API_KEY");
    }

    @Test
    void shouldCreateMonthlyPixCheckoutSendingExpectedJsonPayloads() {
        PaymentGatewayProperties props = new PaymentGatewayProperties(
                "ASAAS", "https://api-sandbox.asaas.com/v3/", "secret-key-123", "wh-sec", 5);
        assertThat(props.baseUrl()).isEqualTo("https://api-sandbox.asaas.com/v3");

        RestClient.Builder builder = RestClient.builder().baseUrl(props.baseUrl());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        AsaasPaymentGatewayClient client = new AsaasPaymentGatewayClient(props, builder.build(), FIXED_CLOCK);

        server.expect(requestTo("https://api-sandbox.asaas.com/v3/customers"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("access_token", "secret-key-123"))
                .andExpect(jsonPath("$.name").value("Marina"))
                .andExpect(jsonPath("$.email").value("marina@example.com"))
                .andExpect(jsonPath("$.externalReference").value("42"))
                .andExpect(jsonPath("$.cpfCnpj").value("12345678909"))
                .andRespond(withSuccess("{\"id\":\"cus_001\"}", MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://api-sandbox.asaas.com/v3/subscriptions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("access_token", "secret-key-123"))
                .andExpect(jsonPath("$.customer").value("cus_001"))
                .andExpect(jsonPath("$.billingType").value("PIX"))
                .andExpect(jsonPath("$.value").value(19.90))
                .andExpect(jsonPath("$.nextDueDate").value("2026-12-03"))
                .andExpect(jsonPath("$.cycle").value("MONTHLY"))
                .andExpect(jsonPath("$.externalReference").value("42"))
                .andRespond(withSuccess("{\"id\":\"sub_001\"}", MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://api-sandbox.asaas.com/v3/subscriptions/sub_001/payments"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("access_token", "secret-key-123"))
                .andRespond(withSuccess(
                        "{\"data\":[{\"id\":\"pay_001\",\"invoiceUrl\":\"https://sandbox.asaas.com/i/pay_001\",\"status\":\"PENDING\"}]}",
                        MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://api-sandbox.asaas.com/v3/payments/pay_001/pixQrCode"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("access_token", "secret-key-123"))
                .andRespond(withSuccess(
                        "{\"encodedImage\":\"BASE64_QR\",\"payload\":\"000201PIXCOPIAECOLA\"}",
                        MediaType.APPLICATION_JSON));

        GatewayCheckoutResult result = client.createSubscriptionCheckout(new CreateCheckoutCommand(
                42L, "Marina", "marina@example.com", "12345678909",
                BillingCycle.MONTHLY, PaymentMethod.PIX, new BigDecimal("19.90")));

        server.verify();
        assertThat(result.provider()).isEqualTo("ASAAS");
        assertThat(result.externalSubscriptionId()).isEqualTo("sub_001");
        assertThat(result.externalPaymentId()).isEqualTo("pay_001");
        assertThat(result.checkoutUrl()).isEqualTo("https://sandbox.asaas.com/i/pay_001");
        assertThat(result.pixCopyPaste()).isEqualTo("000201PIXCOPIAECOLA");
        assertThat(result.pixQrCodeBase64()).isEqualTo("BASE64_QR");
    }

    @Test
    void shouldCreateAnnualCreditCardCheckoutWithoutFetchingPixQrCode() {
        PaymentGatewayProperties props = new PaymentGatewayProperties(
                "ASAAS", "https://api-sandbox.asaas.com/v3", "secret-key-123", "wh-sec", 5);
        RestClient.Builder builder = RestClient.builder().baseUrl(props.baseUrl());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        AsaasPaymentGatewayClient client = new AsaasPaymentGatewayClient(props, builder.build(), FIXED_CLOCK);

        server.expect(requestTo("https://api-sandbox.asaas.com/v3/customers"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.cpfCnpj").doesNotExist())
                .andRespond(withSuccess("{\"id\":\"cus_cc\"}", MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://api-sandbox.asaas.com/v3/subscriptions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.billingType").value("CREDIT_CARD"))
                .andExpect(jsonPath("$.value").value(149.00))
                .andExpect(jsonPath("$.cycle").value("YEARLY"))
                .andRespond(withSuccess("{\"id\":\"sub_cc\"}", MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://api-sandbox.asaas.com/v3/subscriptions/sub_cc/payments"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"data\":[{\"id\":\"pay_cc\",\"invoiceUrl\":\"https://sandbox.asaas.com/i/pay_cc\",\"status\":\"PENDING\"}]}",
                        MediaType.APPLICATION_JSON));

        GatewayCheckoutResult result = client.createSubscriptionCheckout(new CreateCheckoutCommand(
                42L, "Marina", "marina@example.com", null,
                BillingCycle.ANNUAL, PaymentMethod.CREDIT_CARD, new BigDecimal("149.00")));

        server.verify();
        assertThat(result.externalSubscriptionId()).isEqualTo("sub_cc");
        assertThat(result.externalPaymentId()).isEqualTo("pay_cc");
        assertThat(result.checkoutUrl()).isEqualTo("https://sandbox.asaas.com/i/pay_cc");
        assertThat(result.pixCopyPaste()).isNull();
        assertThat(result.pixQrCodeBase64()).isNull();
    }

    @Test
    void shouldCancelCreatedSubscriptionWhenDownstreamStepFailsOrPixPayloadMissing() {
        PaymentGatewayProperties props = new PaymentGatewayProperties(
                "ASAAS", "https://api-sandbox.asaas.com/v3", "secret-key-123", "wh-sec", 5);
        RestClient.Builder builder = RestClient.builder().baseUrl(props.baseUrl());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        AsaasPaymentGatewayClient client = new AsaasPaymentGatewayClient(props, builder.build(), FIXED_CLOCK);

        // Falha ao consultar cobranca apos criar sub_orphan -> deve cancelar sub_orphan
        server.expect(requestTo("https://api-sandbox.asaas.com/v3/customers"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"id\":\"cus_002\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api-sandbox.asaas.com/v3/subscriptions"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"id\":\"sub_orphan\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api-sandbox.asaas.com/v3/subscriptions/sub_orphan/payments"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withServerError());
        server.expect(requestTo("https://api-sandbox.asaas.com/v3/subscriptions/sub_orphan"))
                .andExpect(method(HttpMethod.DELETE))
                .andExpect(header("access_token", "secret-key-123"))
                .andRespond(withSuccess("{\"deleted\":true}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.createSubscriptionCheckout(new CreateCheckoutCommand(
                42L, "Marina", "marina@example.com", null,
                BillingCycle.MONTHLY, PaymentMethod.PIX, new BigDecimal("19.90"))))
                .isInstanceOf(ServiceUnavailableException.class);
        server.verify();

        // PIX sem payload copia-e-cola -> tambem compensa e lanca 503
        server.reset();
        server.expect(requestTo("https://api-sandbox.asaas.com/v3/customers"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"id\":\"cus_003\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api-sandbox.asaas.com/v3/subscriptions"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"id\":\"sub_nopix\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api-sandbox.asaas.com/v3/subscriptions/sub_nopix/payments"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"data\":[{\"id\":\"pay_003\",\"invoiceUrl\":\"https://sandbox.asaas.com/i/pay_003\",\"status\":\"PENDING\"}]}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api-sandbox.asaas.com/v3/payments/pay_003/pixQrCode"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"encodedImage\":\"BASE64\",\"payload\":\"\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api-sandbox.asaas.com/v3/subscriptions/sub_nopix"))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withSuccess("{\"deleted\":true}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.createSubscriptionCheckout(new CreateCheckoutCommand(
                42L, "Marina", "marina@example.com", null,
                BillingCycle.MONTHLY, PaymentMethod.PIX, new BigDecimal("19.90"))))
                .isInstanceOf(ServiceUnavailableException.class)
                .hasMessageContaining("PIX");
        server.verify();
    }
}
