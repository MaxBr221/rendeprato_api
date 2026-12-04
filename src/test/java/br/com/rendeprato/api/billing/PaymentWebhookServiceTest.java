package br.com.rendeprato.api.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.rendeprato.api.auth.UserAccount;
import br.com.rendeprato.api.auth.UserAccountRepository;
import br.com.rendeprato.api.auth.UserRole;
import br.com.rendeprato.api.billing.AsaasWebhookPayload.WebhookPaymentData;
import br.com.rendeprato.api.billing.AsaasWebhookPayload.WebhookSubscriptionData;
import br.com.rendeprato.api.common.ServiceUnavailableException;
import br.com.rendeprato.api.common.UnauthorizedException;
import br.com.rendeprato.api.config.PaymentGatewayProperties;
import jakarta.validation.ConstraintViolationException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

class PaymentWebhookServiceTest {

    private static final String SECRET = "secret-webhook-tok";

    private PaymentWebhookEventRepository webhookEventRepository;
    private PaymentCheckoutRepository paymentCheckoutRepository;
    private UserAccountRepository userAccountRepository;
    private BillingService billingService;
    private PaymentWebhookService webhookService;

    private UserAccount user;
    private PaymentCheckout checkout;

    @BeforeEach
    void setUp() {
        webhookEventRepository = mock(PaymentWebhookEventRepository.class);
        paymentCheckoutRepository = mock(PaymentCheckoutRepository.class);
        userAccountRepository = mock(UserAccountRepository.class);
        billingService = mock(BillingService.class);

        PaymentGatewayProperties props = new PaymentGatewayProperties(
                "ASAAS", "https://api-sandbox.asaas.com/v3", "api-key", SECRET, 5);
        webhookService = new PaymentWebhookService(
                props,
                webhookEventRepository,
                paymentCheckoutRepository,
                userAccountRepository,
                billingService,
                mock(PlatformTransactionManager.class),
                Clock.fixed(Instant.parse("2026-12-03T12:00:00Z"), ZoneOffset.UTC));

        user = new UserAccount("Marina", "marina@example.com", "hash", UserRole.USER);
        ReflectionTestUtils.setField(user, "id", 10L);
        when(userAccountRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(user));
        when(userAccountRepository.existsById(10L)).thenReturn(true);

        checkout = new PaymentCheckout(
                user,
                "ASAAS",
                "sub_1",
                "pay_1",
                BillingCycle.ANNUAL,
                PaymentMethod.CREDIT_CARD,
                new BigDecimal("149.00"),
                "https://asaas/i/pay_1",
                null,
                null,
                OffsetDateTime.now(ZoneOffset.UTC));
        when(paymentCheckoutRepository.findByProviderAndExternalPaymentId("ASAAS", "pay_1"))
                .thenReturn(Optional.of(checkout));
        when(paymentCheckoutRepository.findByProviderAndExternalPaymentIdForUpdate("ASAAS", "pay_1"))
                .thenReturn(Optional.of(checkout));
    }

    @Test
    void shouldAuthenticateSecretBeforeValidatingPayloadAndGuardUnconfiguredSecret() {
        AsaasWebhookPayload blankPayload = new AsaasWebhookPayload(null, null, null, null);

        // Sem segredo ou segredo errado deve responder 401 ANTES da validacao 400
        assertThatThrownBy(() -> webhookService.processAsaasWebhook("wrong-token", blankPayload))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> webhookService.processAsaasWebhook(null, blankPayload))
                .isInstanceOf(UnauthorizedException.class);

        // Segredo valido com payload invalido dispara ConstraintViolationException (400)
        assertThatThrownBy(() -> webhookService.processAsaasWebhook(SECRET, blankPayload))
                .isInstanceOf(ConstraintViolationException.class);

        PaymentGatewayProperties unconfigured = new PaymentGatewayProperties(
                "ASAAS", "https://api-sandbox.asaas.com/v3", "", "", 5);
        PaymentWebhookService unconfiguredSvc = new PaymentWebhookService(
                unconfigured, webhookEventRepository, paymentCheckoutRepository, userAccountRepository,
                billingService, mock(PlatformTransactionManager.class), Clock.systemUTC());

        assertThatThrownBy(() -> unconfiguredSvc.processAsaasWebhook("any", blankPayload))
                .isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void shouldHandleConfirmationDedupOverdueCancelAndIdempotentReplay() {
        AsaasWebhookPayload confirm = new AsaasWebhookPayload(
                "evt_confirm", "PAYMENT_CONFIRMED",
                new WebhookPaymentData("pay_1", "sub_1", "10", new BigDecimal("149.00"), "CONFIRMED"),
                null);

        when(webhookEventRepository.findByProviderAndExternalEventId("ASAAS", "evt_confirm"))
                .thenReturn(Optional.empty());

        WebhookAckResponse ack1 = webhookService.processAsaasWebhook(SECRET, confirm);
        assertThat(ack1.alreadyProcessed()).isFalse();
        assertThat(ack1.outcome()).isEqualTo("PRO_ACTIVATED");
        assertThat(checkout.getStatus()).isEqualTo(CheckoutStatus.CONFIRMED);
        verify(billingService).activateProForUser(10L, 365);

        // Retry idempotente do mesmo eventId nao chama activateProForUser novamente
        when(webhookEventRepository.findByProviderAndExternalEventId("ASAAS", "evt_confirm"))
                .thenReturn(Optional.of(new PaymentWebhookEvent(
                        "ASAAS", "evt_confirm", "PAYMENT_CONFIRMED", "pay_1", "sub_1",
                        "PRO_ACTIVATED", OffsetDateTime.now(ZoneOffset.UTC))));
        WebhookAckResponse ackReplay = webhookService.processAsaasWebhook(SECRET, confirm);
        assertThat(ackReplay.alreadyProcessed()).isTrue();
        verify(billingService, times(1)).activateProForUser(10L, 365);

        // Novo eventId PAYMENT_RECEIVED para o mesmo pay_1 nao reestende o ciclo PRO
        AsaasWebhookPayload receivedDup = new AsaasWebhookPayload(
                "evt_received", "PAYMENT_RECEIVED",
                new WebhookPaymentData("pay_1", "sub_1", "10", new BigDecimal("149.00"), "RECEIVED"),
                null);
        when(webhookEventRepository.findByProviderAndExternalEventId("ASAAS", "evt_received"))
                .thenReturn(Optional.empty());
        when(webhookEventRepository.existsByProviderAndExternalPaymentIdAndProcessingOutcome(
                "ASAAS", "pay_1", "PRO_ACTIVATED")).thenReturn(true);

        WebhookAckResponse ackReceived = webhookService.processAsaasWebhook(SECRET, receivedDup);
        assertThat(ackReceived.alreadyProcessed()).isFalse();
        assertThat(ackReceived.outcome()).isEqualTo("ALREADY_CONFIRMED_FOR_PAYMENT");
        verify(billingService, times(1)).activateProForUser(10L, 365);

        // PAYMENT_OVERDUE quando assinatura e PRO -> MARKED_PAST_DUE
        when(billingService.markPastDueIfProForUser(10L)).thenReturn(true);
        AsaasWebhookPayload overdue = new AsaasWebhookPayload(
                "evt_overdue", "PAYMENT_OVERDUE",
                new WebhookPaymentData("pay_1", "sub_1", "10", new BigDecimal("149.00"), "OVERDUE"),
                null);
        WebhookAckResponse overdueAck = webhookService.processAsaasWebhook(SECRET, overdue);
        assertThat(overdueAck.outcome()).isEqualTo("MARKED_PAST_DUE");
        assertThat(checkout.getStatus()).isEqualTo(CheckoutStatus.FAILED);
        verify(billingService).markPastDueIfProForUser(10L);

        // SUBSCRIPTION_DELETED -> cancelForUser
        AsaasWebhookPayload canceled = new AsaasWebhookPayload(
                "evt_cancel", "SUBSCRIPTION_DELETED",
                new WebhookPaymentData("pay_1", "sub_1", "10", new BigDecimal("149.00"), "DELETED"),
                null);
        WebhookAckResponse cancelAck = webhookService.processAsaasWebhook(SECRET, canceled);
        assertThat(cancelAck.outcome()).isEqualTo("SUBSCRIPTION_CANCELED");
        verify(billingService).cancelForUser(10L);
        verify(webhookEventRepository, never()).delete(any());
    }

    @Test
    void shouldHandleUnderpaidOutOfOrderOverdueOnFreeAndEdgeWebhookCases() {
        // 1. Subpagamento ignora ativacao PRO
        AsaasWebhookPayload underpaid = new AsaasWebhookPayload(
                "evt_under", "PAYMENT_CONFIRMED",
                new WebhookPaymentData("pay_1", "sub_1", "10", new BigDecimal("10.00"), "CONFIRMED"),
                null);
        WebhookAckResponse underAck = webhookService.processAsaasWebhook(SECRET, underpaid);
        assertThat(underAck.outcome()).isEqualTo("IGNORED_UNDERPAID");
        assertThat(checkout.getStatus()).isEqualTo(CheckoutStatus.PENDING);
        verify(billingService, never()).activateProForUser(anyLong(), anyInt());

        // 2. PAYMENT_REFUNDED marca checkout como REFUNDED e cancela assinatura
        AsaasWebhookPayload refund = new AsaasWebhookPayload(
                "evt_refund", "PAYMENT_REFUNDED",
                new WebhookPaymentData("pay_1", "sub_1", "10", new BigDecimal("149.00"), "REFUNDED"),
                null);
        WebhookAckResponse refundAck = webhookService.processAsaasWebhook(SECRET, refund);
        assertThat(refundAck.outcome()).isEqualTo("SUBSCRIPTION_CANCELED");
        assertThat(checkout.getStatus()).isEqualTo(CheckoutStatus.REFUNDED);

        // 3. PAYMENT_CONFIRMED tardio em checkout REFUNDED retorna IGNORED_OUT_OF_ORDER
        AsaasWebhookPayload lateConfirm = new AsaasWebhookPayload(
                "evt_late", "PAYMENT_CONFIRMED",
                new WebhookPaymentData("pay_1", "sub_1", "10", new BigDecimal("149.00"), "CONFIRMED"),
                null);
        WebhookAckResponse lateAck = webhookService.processAsaasWebhook(SECRET, lateConfirm);
        assertThat(lateAck.outcome()).isEqualTo("IGNORED_OUT_OF_ORDER");
        verify(billingService, never()).activateProForUser(anyLong(), anyInt());

        // 4. PAYMENT_OVERDUE de cobranca futura (pay_2) nao sobrescreve status de pay_1 e respeita FREE/CANCELED
        checkout.updateStatus(CheckoutStatus.CONFIRMED, OffsetDateTime.now(ZoneOffset.UTC));
        when(paymentCheckoutRepository.findFirstByProviderAndExternalSubscriptionIdOrderByCreatedAtDesc("ASAAS", "sub_1"))
                .thenReturn(Optional.of(checkout));
        when(paymentCheckoutRepository.findFirstByProviderAndExternalSubscriptionIdOrderByCreatedAtDescForUpdate(
                "ASAAS", "sub_1")).thenReturn(Optional.of(checkout));
        when(billingService.markPastDueIfProForUser(10L)).thenReturn(false);

        AsaasWebhookPayload renewalOverdue = new AsaasWebhookPayload(
                "evt_renewal_overdue", "PAYMENT_OVERDUE",
                new WebhookPaymentData("pay_2", "sub_1", "10", new BigDecimal("149.00"), "OVERDUE"),
                null);
        WebhookAckResponse renewalAck = webhookService.processAsaasWebhook(SECRET, renewalOverdue);
        assertThat(renewalAck.outcome()).isEqualTo("IGNORED_SUBSCRIPTION_STATE");
        assertThat(checkout.getStatus()).isEqualTo(CheckoutStatus.CONFIRMED);

        // 5. Evento desconhecido e alvo desconhecido sao registrados com outcome explicito
        WebhookAckResponse ignoredType = webhookService.processAsaasWebhook(SECRET, new AsaasWebhookPayload(
                "evt_other", "PAYMENT_CREATED",
                new WebhookPaymentData("pay_1", "sub_1", "10", new BigDecimal("149.00"), "PENDING"),
                null));
        assertThat(ignoredType.outcome()).isEqualTo("IGNORED_EVENT_TYPE");

        WebhookAckResponse unknownTarget = webhookService.processAsaasWebhook(SECRET, new AsaasWebhookPayload(
                "evt_unknown", "PAYMENT_CONFIRMED",
                new WebhookPaymentData("pay_999", "sub_999", "abc", new BigDecimal("19.90"), "CONFIRMED"),
                null));
        assertThat(unknownTarget.outcome()).isEqualTo("IGNORED_UNKNOWN_TARGET");

        // 6. Fallback por externalReference ativa PRO quando checkout nao esta na base
        WebhookAckResponse extRefAck = webhookService.processAsaasWebhook(SECRET, new AsaasWebhookPayload(
                "evt_extref", "PAYMENT_CONFIRMED",
                null,
                new WebhookSubscriptionData("sub_ext", "10", "ACTIVE")));
        assertThat(extRefAck.outcome()).isEqualTo("PRO_ACTIVATED");
        verify(billingService).activateProForUser(10L, 30);

        // 7. Usuario inativo registra IGNORED_INACTIVE_USER sem alterar BillingService
        ReflectionTestUtils.setField(user, "active", false);
        WebhookAckResponse inactiveAck = webhookService.processAsaasWebhook(SECRET, new AsaasWebhookPayload(
                "evt_inactive", "PAYMENT_CONFIRMED",
                new WebhookPaymentData("pay_3", "sub_3", "10", new BigDecimal("19.90"), "CONFIRMED"),
                null));
        assertThat(inactiveAck.outcome()).isEqualTo("IGNORED_INACTIVE_USER");
    }
}
