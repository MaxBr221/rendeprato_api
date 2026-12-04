package br.com.rendeprato.api.billing;

import br.com.rendeprato.api.auth.UserAccount;
import br.com.rendeprato.api.auth.UserAccountRepository;
import br.com.rendeprato.api.billing.AsaasWebhookPayload.WebhookPaymentData;
import br.com.rendeprato.api.billing.AsaasWebhookPayload.WebhookSubscriptionData;
import br.com.rendeprato.api.common.ServiceUnavailableException;
import br.com.rendeprato.api.common.UnauthorizedException;
import br.com.rendeprato.api.config.PaymentGatewayProperties;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Processa eventos de webhook de pagamento com autenticacao por segredo e idempotencia estrita.
 */
@Service
public class PaymentWebhookService {

    private static final String PROVIDER_ASAAS = AsaasPaymentGatewayClient.PROVIDER_NAME;
    private static final Validator DEFAULT_VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    private final PaymentGatewayProperties gatewayProperties;
    private final PaymentWebhookEventRepository webhookEventRepository;
    private final PaymentCheckoutRepository paymentCheckoutRepository;
    private final UserAccountRepository userAccountRepository;
    private final BillingService billingService;
    private final TransactionTemplate transactionTemplate;
    private final Validator validator;
    private final Clock clock;

    @Autowired
    public PaymentWebhookService(
            PaymentGatewayProperties gatewayProperties,
            PaymentWebhookEventRepository webhookEventRepository,
            PaymentCheckoutRepository paymentCheckoutRepository,
            UserAccountRepository userAccountRepository,
            BillingService billingService,
            PlatformTransactionManager transactionManager,
            Validator validator
    ) {
        this(
                gatewayProperties,
                webhookEventRepository,
                paymentCheckoutRepository,
                userAccountRepository,
                billingService,
                transactionManager,
                validator,
                Clock.systemUTC());
    }

    public PaymentWebhookService(
            PaymentGatewayProperties gatewayProperties,
            PaymentWebhookEventRepository webhookEventRepository,
            PaymentCheckoutRepository paymentCheckoutRepository,
            UserAccountRepository userAccountRepository,
            BillingService billingService,
            PlatformTransactionManager transactionManager,
            Clock clock
    ) {
        this(
                gatewayProperties,
                webhookEventRepository,
                paymentCheckoutRepository,
                userAccountRepository,
                billingService,
                transactionManager,
                DEFAULT_VALIDATOR,
                clock);
    }

    public PaymentWebhookService(
            PaymentGatewayProperties gatewayProperties,
            PaymentWebhookEventRepository webhookEventRepository,
            PaymentCheckoutRepository paymentCheckoutRepository,
            UserAccountRepository userAccountRepository,
            BillingService billingService,
            PlatformTransactionManager transactionManager,
            Validator validator,
            Clock clock
    ) {
        this.gatewayProperties = gatewayProperties;
        this.webhookEventRepository = webhookEventRepository;
        this.paymentCheckoutRepository = paymentCheckoutRepository;
        this.userAccountRepository = userAccountRepository;
        this.billingService = billingService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.validator = validator;
        this.clock = clock;
    }

    public WebhookAckResponse processAsaasWebhook(String headerToken, AsaasWebhookPayload payload) {
        // Autentica segredo antes de validar campos do payload para nao expor detalhes nem aceitar 400 sem segredo.
        verifyWebhookSecret(headerToken);
        validatePayload(payload);

        try {
            return transactionTemplate.execute(status -> processWithinTransaction(payload));
        } catch (DataIntegrityViolationException concurrentRetry) {
            return webhookEventRepository.findByProviderAndExternalEventId(PROVIDER_ASAAS, payload.id())
                    .map(existing -> duplicateAck(payload, existing))
                    .orElseThrow(() -> concurrentRetry);
        }
    }

    private WebhookAckResponse processWithinTransaction(AsaasWebhookPayload payload) {
        Optional<PaymentWebhookEvent> existing = webhookEventRepository
                .findByProviderAndExternalEventId(PROVIDER_ASAAS, payload.id());
        if (existing.isPresent()) {
            return duplicateAck(payload, existing.get());
        }

        String paymentId = normalizeBlank(extractPaymentId(payload));
        String subscriptionId = normalizeBlank(extractSubscriptionId(payload));
        Optional<ResolvedCheckout> hintedCheckout = resolveCheckoutNonLocking(paymentId, subscriptionId);
        Long userId = resolveUserId(hintedCheckout.map(ResolvedCheckout::checkout), payload);
        OffsetDateTime now = OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC);

        String outcome;
        if (userId == null) {
            outcome = "IGNORED_UNKNOWN_TARGET";
        } else {
            // Mantem hierarquia estrita de locks: users -> payment_checkouts / user_subscriptions -> payment_webhook_events.
            Optional<UserAccount> lockedUser = userAccountRepository.findByIdForUpdate(userId);
            Optional<PaymentWebhookEvent> lockedExisting = webhookEventRepository
                    .findByProviderAndExternalEventId(PROVIDER_ASAAS, payload.id());
            if (lockedExisting.isPresent()) {
                return duplicateAck(payload, lockedExisting.get());
            }

            if (lockedUser.isEmpty() || !lockedUser.get().isActive()) {
                outcome = "IGNORED_INACTIVE_USER";
            } else {
                Optional<ResolvedCheckout> lockedCheckout = resolveCheckoutForUpdate(paymentId, subscriptionId);
                outcome = applyEvent(payload, paymentId, userId, lockedCheckout, now);
            }
        }

        webhookEventRepository.saveAndFlush(new PaymentWebhookEvent(
                PROVIDER_ASAAS,
                payload.id(),
                payload.event(),
                paymentId,
                subscriptionId,
                outcome,
                now));

        return new WebhookAckResponse(PROVIDER_ASAAS, payload.id(), payload.event(), false, outcome);
    }

    private String applyEvent(
            AsaasWebhookPayload payload,
            String paymentId,
            Long userId,
            Optional<ResolvedCheckout> resolvedOpt,
            OffsetDateTime now
    ) {
        String eventType = payload.event();
        return switch (eventType) {
            case "PAYMENT_CONFIRMED", "PAYMENT_RECEIVED" -> {
                if (paymentId != null && webhookEventRepository
                        .existsByProviderAndExternalPaymentIdAndProcessingOutcome(
                                PROVIDER_ASAAS, paymentId, "PRO_ACTIVATED")) {
                    yield "ALREADY_CONFIRMED_FOR_PAYMENT";
                }

                Optional<PaymentCheckout> exactCheckout = resolvedOpt
                        .filter(ResolvedCheckout::exactPaymentMatch)
                        .map(ResolvedCheckout::checkout);
                if (exactCheckout.isPresent()) {
                    PaymentCheckout checkout = exactCheckout.get();
                    if (checkout.getStatus() == CheckoutStatus.CANCELED
                            || checkout.getStatus() == CheckoutStatus.REFUNDED) {
                        yield "IGNORED_OUT_OF_ORDER";
                    }
                    if (payload.payment() != null && payload.payment().value() != null
                            && payload.payment().value().compareTo(checkout.getAmountBrl()) < 0) {
                        yield "IGNORED_UNDERPAID";
                    }
                    checkout.updateStatus(CheckoutStatus.CONFIRMED, now);
                    paymentCheckoutRepository.saveAndFlush(checkout);
                }

                int cycleDays = resolvedOpt
                        .map(r -> r.checkout().getBillingCycle().cycleDays())
                        .orElse(BillingCycle.MONTHLY.cycleDays());
                billingService.activateProForUser(userId, cycleDays);
                yield "PRO_ACTIVATED";
            }
            case "PAYMENT_OVERDUE" -> {
                resolvedOpt.filter(ResolvedCheckout::exactPaymentMatch)
                        .map(ResolvedCheckout::checkout)
                        .ifPresent(checkout -> {
                            checkout.updateStatus(CheckoutStatus.FAILED, now);
                            paymentCheckoutRepository.saveAndFlush(checkout);
                        });
                boolean transitioned = billingService.markPastDueIfProForUser(userId);
                yield transitioned ? "MARKED_PAST_DUE" : "IGNORED_SUBSCRIPTION_STATE";
            }
            case "SUBSCRIPTION_DELETED", "SUBSCRIPTION_INACTIVATED",
                 "PAYMENT_DELETED", "PAYMENT_REFUNDED", "PAYMENT_CHARGEBACK_REQUESTED" -> {
                boolean subscriptionScopedEvent = "SUBSCRIPTION_DELETED".equals(eventType)
                        || "SUBSCRIPTION_INACTIVATED".equals(eventType);
                CheckoutStatus nextStatus = ("PAYMENT_REFUNDED".equals(eventType)
                        || "PAYMENT_CHARGEBACK_REQUESTED".equals(eventType))
                        ? CheckoutStatus.REFUNDED
                        : CheckoutStatus.CANCELED;
                resolvedOpt
                        .filter(r -> r.exactPaymentMatch() || subscriptionScopedEvent)
                        .map(ResolvedCheckout::checkout)
                        .ifPresent(checkout -> {
                            checkout.updateStatus(nextStatus, now);
                            paymentCheckoutRepository.saveAndFlush(checkout);
                        });
                billingService.cancelForUser(userId);
                yield "SUBSCRIPTION_CANCELED";
            }
            default -> "IGNORED_EVENT_TYPE";
        };
    }

    private void verifyWebhookSecret(String headerToken) {
        if (!gatewayProperties.isWebhookTokenConfigured()) {
            throw new ServiceUnavailableException(
                    "Webhook indisponivel: configure ASAAS_WEBHOOK_TOKEN para validar eventos.");
        }
        if (headerToken == null || headerToken.isBlank()) {
            throw new UnauthorizedException("Token de autenticacao do webhook ausente.");
        }
        byte[] expected = gatewayProperties.webhookToken().trim().getBytes(StandardCharsets.UTF_8);
        byte[] actual = headerToken.trim().getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, actual)) {
            throw new UnauthorizedException("Token de autenticacao do webhook invalido.");
        }
    }

    private void validatePayload(AsaasWebhookPayload payload) {
        Set<ConstraintViolation<AsaasWebhookPayload>> violations = validator.validate(payload);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
    }

    private WebhookAckResponse duplicateAck(AsaasWebhookPayload payload, PaymentWebhookEvent existing) {
        return new WebhookAckResponse(
                PROVIDER_ASAAS,
                payload.id(),
                payload.event(),
                true,
                existing.getProcessingOutcome());
    }

    private Optional<ResolvedCheckout> resolveCheckoutNonLocking(String paymentId, String subscriptionId) {
        if (paymentId != null) {
            Optional<PaymentCheckout> byPayment = paymentCheckoutRepository
                    .findByProviderAndExternalPaymentId(PROVIDER_ASAAS, paymentId);
            if (byPayment.isPresent()) {
                return byPayment.map(c -> new ResolvedCheckout(c, true));
            }
        }
        if (subscriptionId != null) {
            return paymentCheckoutRepository
                    .findFirstByProviderAndExternalSubscriptionIdOrderByCreatedAtDesc(PROVIDER_ASAAS, subscriptionId)
                    .map(c -> new ResolvedCheckout(c, false));
        }
        return Optional.empty();
    }

    private Optional<ResolvedCheckout> resolveCheckoutForUpdate(String paymentId, String subscriptionId) {
        if (paymentId != null) {
            Optional<PaymentCheckout> byPayment = paymentCheckoutRepository
                    .findByProviderAndExternalPaymentIdForUpdate(PROVIDER_ASAAS, paymentId);
            if (byPayment.isPresent()) {
                return byPayment.map(c -> new ResolvedCheckout(c, true));
            }
        }
        if (subscriptionId != null) {
            return paymentCheckoutRepository
                    .findFirstByProviderAndExternalSubscriptionIdOrderByCreatedAtDescForUpdate(
                            PROVIDER_ASAAS, subscriptionId)
                    .map(c -> new ResolvedCheckout(c, false));
        }
        return Optional.empty();
    }

    private Long resolveUserId(Optional<PaymentCheckout> checkoutOpt, AsaasWebhookPayload payload) {
        if (checkoutOpt.isPresent()) {
            return checkoutOpt.get().getUser().getId();
        }
        WebhookPaymentData p = payload.payment();
        if (p != null && p.externalReference() != null) {
            Long parsed = parseUserId(p.externalReference());
            if (parsed != null && userAccountRepository.existsById(parsed)) {
                return parsed;
            }
        }
        WebhookSubscriptionData s = payload.subscription();
        if (s != null && s.externalReference() != null) {
            Long parsed = parseUserId(s.externalReference());
            if (parsed != null && userAccountRepository.existsById(parsed)) {
                return parsed;
            }
        }
        return null;
    }

    private Long parseUserId(String raw) {
        try {
            long id = Long.parseLong(raw.trim());
            return id > 0 ? id : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String normalizeBlank(String value) {
        return value != null && !value.isBlank() ? value.trim() : null;
    }

    private String extractPaymentId(AsaasWebhookPayload payload) {
        return payload.payment() != null ? payload.payment().id() : null;
    }

    private String extractSubscriptionId(AsaasWebhookPayload payload) {
        if (payload.payment() != null && payload.payment().subscription() != null
                && !payload.payment().subscription().isBlank()) {
            return payload.payment().subscription();
        }
        return payload.subscription() != null ? payload.subscription().id() : null;
    }

    private record ResolvedCheckout(PaymentCheckout checkout, boolean exactPaymentMatch) {
    }
}
