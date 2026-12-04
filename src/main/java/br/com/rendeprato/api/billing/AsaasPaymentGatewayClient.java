package br.com.rendeprato.api.billing;

import br.com.rendeprato.api.common.ServiceUnavailableException;
import br.com.rendeprato.api.config.PaymentGatewayProperties;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Adaptador HTTP oficial para o gateway Asaas (assinaturas recorrentes PIX e Cartao).
 */
@Component
public class AsaasPaymentGatewayClient implements PaymentGatewayClient {

    public static final String PROVIDER_NAME = "ASAAS";
    private static final Logger log = LoggerFactory.getLogger(AsaasPaymentGatewayClient.class);

    private final PaymentGatewayProperties properties;
    private final RestClient restClient;
    private final Clock clock;

    @Autowired
    public AsaasPaymentGatewayClient(PaymentGatewayProperties properties, RestClient.Builder restClientBuilder) {
        this(properties, configureBuilder(properties, restClientBuilder).build(), Clock.systemUTC());
    }

    AsaasPaymentGatewayClient(
            PaymentGatewayProperties properties,
            RestClient restClient,
            Clock clock
    ) {
        this.properties = properties;
        this.restClient = restClient;
        this.clock = clock;
    }

    private static RestClient.Builder configureBuilder(
            PaymentGatewayProperties properties,
            RestClient.Builder builder
    ) {
        Duration timeout = Duration.ofSeconds(properties.timeoutSeconds());
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(timeout).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(timeout);
        return builder
                .baseUrl(properties.baseUrl())
                .requestFactory(factory);
    }

    @Override
    public GatewayCheckoutResult createSubscriptionCheckout(CreateCheckoutCommand command) {
        if (!properties.isApiKeyConfigured()) {
            throw new ServiceUnavailableException(
                    "Gateway de pagamento indisponivel: configure ASAAS_API_KEY para iniciar o checkout.");
        }

        String apiKey = properties.apiKey().trim();
        String subscriptionId = null;
        try {
            String customerId = createCustomer(apiKey, command);
            subscriptionId = createSubscription(apiKey, customerId, command);
            AsaasPaymentSummary firstPayment = fetchFirstSubscriptionPayment(apiKey, subscriptionId);

            String pixCopyPaste = null;
            String pixQrCodeBase64 = null;
            if (command.paymentMethod() == PaymentMethod.PIX) {
                AsaasPixQrCodeResponse qr = fetchPixQrCode(apiKey, firstPayment.id());
                pixCopyPaste = qr != null ? qr.payload() : null;
                pixQrCodeBase64 = qr != null ? qr.encodedImage() : null;
                if (pixCopyPaste == null || pixCopyPaste.isBlank()) {
                    throw new ServiceUnavailableException(
                            "Gateway nao retornou codigo PIX copia e cola para o checkout.");
                }
            }

            return new GatewayCheckoutResult(
                    PROVIDER_NAME,
                    subscriptionId,
                    firstPayment.id(),
                    firstPayment.invoiceUrl(),
                    pixCopyPaste,
                    pixQrCodeBase64);
        } catch (ServiceUnavailableException ex) {
            if (subscriptionId != null) {
                cancelSubscriptionQuietly(apiKey, subscriptionId);
            }
            throw ex;
        } catch (Exception ex) {
            if (subscriptionId != null) {
                cancelSubscriptionQuietly(apiKey, subscriptionId);
            }
            log.warn("Falha na comunicacao com gateway Asaas: {}", ex.getMessage(), ex);
            throw new ServiceUnavailableException(
                    "Nao foi possivel criar o checkout no gateway de pagamento no momento.", ex);
        }
    }

    private String createCustomer(String apiKey, CreateCheckoutCommand command) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", command.customerName());
        body.put("email", command.customerEmail());
        body.put("externalReference", String.valueOf(command.userId()));
        if (command.cpfCnpj() != null && !command.cpfCnpj().isBlank()) {
            body.put("cpfCnpj", command.cpfCnpj().trim());
        }

        AsaasIdResponse response = restClient.post()
                .uri("/customers")
                .header("access_token", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(AsaasIdResponse.class);

        if (response == null || response.id() == null || response.id().isBlank()) {
            throw new ServiceUnavailableException("Resposta invalida do gateway ao registrar cliente.");
        }
        return response.id();
    }

    private String createSubscription(String apiKey, String customerId, CreateCheckoutCommand command) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("customer", customerId);
        body.put("billingType", command.paymentMethod().name());
        body.put("value", command.amountBrl());
        body.put("nextDueDate", LocalDate.now(clock.withZone(ZoneOffset.UTC)).toString());
        body.put("cycle", command.billingCycle().gatewayCycle());
        body.put("description", "RendePrato PRO - " + command.billingCycle().name());
        body.put("externalReference", String.valueOf(command.userId()));

        AsaasIdResponse response = restClient.post()
                .uri("/subscriptions")
                .header("access_token", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(AsaasIdResponse.class);

        if (response == null || response.id() == null || response.id().isBlank()) {
            throw new ServiceUnavailableException("Resposta invalida do gateway ao criar assinatura recorrente.");
        }
        return response.id();
    }

    private AsaasPaymentSummary fetchFirstSubscriptionPayment(String apiKey, String subscriptionId) {
        AsaasPaymentListResponse response = restClient.get()
                .uri("/subscriptions/{id}/payments", subscriptionId)
                .header("access_token", apiKey)
                .retrieve()
                .body(AsaasPaymentListResponse.class);

        if (response == null || response.data() == null || response.data().isEmpty()
                || response.data().get(0).id() == null || response.data().get(0).id().isBlank()) {
            throw new ServiceUnavailableException("Gateway nao retornou cobranca inicial da assinatura.");
        }
        return response.data().get(0);
    }

    private AsaasPixQrCodeResponse fetchPixQrCode(String apiKey, String paymentId) {
        return restClient.get()
                .uri("/payments/{id}/pixQrCode", paymentId)
                .header("access_token", apiKey)
                .retrieve()
                .body(AsaasPixQrCodeResponse.class);
    }

    private void cancelSubscriptionQuietly(String apiKey, String subscriptionId) {
        try {
            restClient.delete()
                    .uri("/subscriptions/{id}", subscriptionId)
                    .header("access_token", apiKey)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception cleanupEx) {
            log.warn("Falha ao compensar assinatura parcial {} no Asaas: {}", subscriptionId, cleanupEx.getMessage());
        }
    }

    private record AsaasIdResponse(String id) {
    }

    private record AsaasPaymentListResponse(List<AsaasPaymentSummary> data) {
    }

    private record AsaasPaymentSummary(String id, String invoiceUrl, String status) {
    }

    private record AsaasPixQrCodeResponse(String encodedImage, String payload) {
    }
}
