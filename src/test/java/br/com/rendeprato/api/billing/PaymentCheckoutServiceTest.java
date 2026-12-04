package br.com.rendeprato.api.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.rendeprato.api.auth.UserAccount;
import br.com.rendeprato.api.auth.UserAccountRepository;
import br.com.rendeprato.api.auth.UserProfileService;
import br.com.rendeprato.api.auth.UserRole;
import br.com.rendeprato.api.billing.PaymentGatewayClient.CreateCheckoutCommand;
import br.com.rendeprato.api.billing.PaymentGatewayClient.GatewayCheckoutResult;
import br.com.rendeprato.api.common.UnauthorizedException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

class PaymentCheckoutServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-03T12:00:00Z"), ZoneOffset.UTC);

    private UserProfileService userProfileService;
    private UserAccountRepository userAccountRepository;
    private PaymentCheckoutRepository paymentCheckoutRepository;
    private PaymentGatewayClient paymentGatewayClient;
    private PaymentCheckoutService checkoutService;

    private Jwt jwt;
    private UserAccount user;

    @BeforeEach
    void setUp() {
        userProfileService = mock(UserProfileService.class);
        userAccountRepository = mock(UserAccountRepository.class);
        paymentCheckoutRepository = mock(PaymentCheckoutRepository.class);
        paymentGatewayClient = mock(PaymentGatewayClient.class);

        checkoutService = new PaymentCheckoutService(
                userProfileService,
                userAccountRepository,
                paymentCheckoutRepository,
                paymentGatewayClient,
                mock(PlatformTransactionManager.class),
                FIXED_CLOCK);

        jwt = Jwt.withTokenValue("tok")
                .header("alg", "none")
                .subject("15")
                .build();
        user = new UserAccount("Carlos", "carlos@example.com", "hash", UserRole.USER);
        ReflectionTestUtils.setField(user, "id", 15L);
        when(userProfileService.requireActiveUser(jwt)).thenReturn(user);
    }

    @Test
    void shouldUseAuthoritativePricingNormalizeBlankCpfAndPersistCheckout() {
        when(userAccountRepository.findByIdForUpdate(15L)).thenReturn(Optional.of(user));
        when(paymentGatewayClient.createSubscriptionCheckout(any())).thenReturn(new GatewayCheckoutResult(
                "ASAAS", "sub_99", "pay_99", "https://asaas/i/pay_99", null, null));
        when(paymentCheckoutRepository.saveAndFlush(any(PaymentCheckout.class)))
                .thenAnswer(inv -> {
                    PaymentCheckout pc = inv.getArgument(0);
                    ReflectionTestUtils.setField(pc, "id", 500L);
                    return pc;
                });

        CheckoutResponse response = checkoutService.createCheckout(
                jwt,
                new CreateCheckoutRequest(BillingCycle.ANNUAL, PaymentMethod.CREDIT_CARD, "   "));

        ArgumentCaptor<CreateCheckoutCommand> cmdCaptor = ArgumentCaptor.forClass(CreateCheckoutCommand.class);
        verify(paymentGatewayClient).createSubscriptionCheckout(cmdCaptor.capture());
        assertThat(cmdCaptor.getValue().amountBrl()).isEqualByComparingTo("149.00");
        assertThat(cmdCaptor.getValue().cpfCnpj()).isNull();
        assertThat(response.checkoutId()).isEqualTo(500L);
        assertThat(response.amountBrl()).isEqualByComparingTo("149.00");
        assertThat(response.status()).isEqualTo(CheckoutStatus.PENDING);
    }

    @Test
    void shouldRejectInactiveUserBeforePersistingCheckout() {
        UserAccount inactiveAtWrite = new UserAccount("Carlos", "carlos@example.com", "hash", UserRole.USER);
        ReflectionTestUtils.setField(inactiveAtWrite, "id", 15L);
        ReflectionTestUtils.setField(inactiveAtWrite, "active", false);

        when(paymentGatewayClient.createSubscriptionCheckout(any())).thenReturn(new GatewayCheckoutResult(
                "ASAAS", "sub_1", "pay_1", "https://asaas/i/pay_1", "pix", "b64"));
        when(userAccountRepository.findByIdForUpdate(15L)).thenReturn(Optional.of(inactiveAtWrite));

        assertThatThrownBy(() -> checkoutService.createCheckout(
                jwt,
                new CreateCheckoutRequest(BillingCycle.MONTHLY, PaymentMethod.PIX, "12345678909")))
                .isInstanceOf(UnauthorizedException.class);
        verify(paymentCheckoutRepository, never()).saveAndFlush(any());
    }
}
