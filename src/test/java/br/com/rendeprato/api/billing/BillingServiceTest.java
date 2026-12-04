package br.com.rendeprato.api.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.rendeprato.api.auth.UserAccount;
import br.com.rendeprato.api.auth.UserAccountRepository;
import br.com.rendeprato.api.auth.UserProfileService;
import br.com.rendeprato.api.auth.UserRole;
import br.com.rendeprato.api.common.BusinessRuleException;
import br.com.rendeprato.api.common.QuotaExceededException;
import br.com.rendeprato.api.config.BillingProperties;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;

class BillingServiceTest {

    private UserSubscriptionRepository subscriptionRepository;
    private BillingMonthlyUsageRepository usageRepository;
    private UserAccountRepository userAccountRepository;
    private UserProfileService userProfileService;
    private AtomicReference<Instant> currentInstant;
    private Clock mutableClock;

    private BillingService billingService;
    private BillingService restrictedBillingService;

    private UserAccount userA;
    private Jwt jwtUserA;
    private final AtomicReference<UserSubscription> storedSubscription = new AtomicReference<>();
    private final AtomicReference<BillingMonthlyUsage> storedUsage = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        subscriptionRepository = mock(UserSubscriptionRepository.class);
        usageRepository = mock(BillingMonthlyUsageRepository.class);
        userAccountRepository = mock(UserAccountRepository.class);
        userProfileService = mock(UserProfileService.class);
        currentInstant = new AtomicReference<>(Instant.parse("2026-12-03T12:00:00Z"));

        mutableClock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return currentInstant.get();
            }
        };

        BillingProperties openProps = new BillingProperties(2, 1, 2, 3, true);
        billingService = new BillingService(
                subscriptionRepository,
                usageRepository,
                userAccountRepository,
                userProfileService,
                openProps,
                mutableClock);

        BillingProperties restrictedProps = new BillingProperties(2, 1, 2, 3, false);
        restrictedBillingService = new BillingService(
                subscriptionRepository,
                usageRepository,
                userAccountRepository,
                userProfileService,
                restrictedProps,
                mutableClock);

        userA = new UserAccount("Marina", "marina@example.com", "hash", UserRole.USER);
        ReflectionTestUtils.setField(userA, "id", 10L);
        jwtUserA = Jwt.withTokenValue("tok").header("alg", "HS256").subject("10").build();

        when(userProfileService.requireActiveUser(jwtUserA)).thenReturn(userA);
        when(userProfileService.requireActiveUserForUpdate(jwtUserA)).thenReturn(userA);
        when(userAccountRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(userA));

        when(subscriptionRepository.findByUserId(10L)).thenAnswer(inv -> Optional.ofNullable(storedSubscription.get()));
        when(subscriptionRepository.findByUserIdForUpdate(10L))
                .thenAnswer(inv -> Optional.ofNullable(storedSubscription.get()));
        when(subscriptionRepository.saveAndFlush(any(UserSubscription.class))).thenAnswer(inv -> {
            UserSubscription s = inv.getArgument(0);
            storedSubscription.set(s);
            return s;
        });

        when(usageRepository.findByUserIdAndYearMonth(any(), any())).thenAnswer(inv -> {
            String ym = inv.getArgument(1);
            BillingMonthlyUsage current = storedUsage.get();
            if (current == null || !ym.equals(current.getYearMonth())) {
                return Optional.empty();
            }
            return Optional.of(current);
        });
        when(usageRepository.findByUserIdAndYearMonthForUpdate(any(), any())).thenAnswer(inv -> {
            String ym = inv.getArgument(1);
            BillingMonthlyUsage current = storedUsage.get();
            if (current == null || !ym.equals(current.getYearMonth())) {
                return Optional.empty();
            }
            return Optional.of(current);
        });
        when(usageRepository.saveAndFlush(any(BillingMonthlyUsage.class))).thenAnswer(inv -> {
            BillingMonthlyUsage u = inv.getArgument(0);
            storedUsage.set(u);
            return u;
        });
    }

    @Test
    void shouldEnforceAllFreeMonthlyQuotasValidateExceptionFieldsAndResetOnUtcMonthRollover() {
        // Flyer limit = 1
        billingService.consumeQuota(10L, BillingResource.FLYER_EXTRACTION);
        assertThatThrownBy(() -> billingService.assertQuotaAvailable(10L, BillingResource.FLYER_EXTRACTION))
                .isInstanceOfSatisfying(QuotaExceededException.class, ex -> {
                    assertThat(ex.getCode()).isEqualTo("QUOTA_EXCEEDED");
                    assertThat(ex.getResource()).isEqualTo("FLYER_EXTRACTION");
                    assertThat(ex.getUsed()).isEqualTo(1);
                    assertThat(ex.getLimit()).isEqualTo(1);
                    assertThat(ex.getEffectiveTier()).isEqualTo("FREE");
                });

        // Saved plan limit = 2
        billingService.consumeQuota(10L, BillingResource.SAVED_PLAN);
        billingService.consumeQuota(10L, BillingResource.SAVED_PLAN);
        assertThatThrownBy(() -> billingService.consumeQuota(10L, BillingResource.SAVED_PLAN))
                .isInstanceOfSatisfying(QuotaExceededException.class, ex ->
                        assertThat(ex.getResource()).isEqualTo("SAVED_PLAN"));

        // Recipe limit = 2
        billingService.consumeQuota(10L, BillingResource.RECIPE_GENERATION);
        billingService.consumeQuota(10L, BillingResource.RECIPE_GENERATION);
        assertThatThrownBy(() -> billingService.consumeQuota(10L, BillingResource.RECIPE_GENERATION))
                .isInstanceOfSatisfying(QuotaExceededException.class, ex ->
                        assertThat(ex.getResource()).isEqualTo("RECIPE_GENERATION"));

        // Vira o mes UTC -> nova cota mensal disponivel
        currentInstant.set(Instant.parse("2027-01-01T00:05:00Z"));
        billingService.consumeQuota(10L, BillingResource.FLYER_EXTRACTION);
        billingService.consumeQuota(10L, BillingResource.RECIPE_GENERATION);
        billingService.consumeQuota(10L, BillingResource.SAVED_PLAN);

        SubscriptionStatusResponse status = billingService.getSubscriptionStatus(jwtUserA);
        assertThat(status.effectiveTier()).isEqualTo(PlanTier.FREE);
        assertThat(status.currentYearMonth()).isEqualTo("2027-01");
        assertThat(status.usage().flyerExtractionsUsed()).isEqualTo(1);
        assertThat(status.usage().recipesUsed()).isEqualTo(1);
        assertThat(status.usage().savedPlansUsed()).isEqualTo(1);
    }

    @Test
    void shouldProtectProSelfServiceRejectInvalidPastDueAndHandleGraceBoundaryAndCycleExpiry() {
        // Sem permissao self-service, usuario comum recebe AccessDeniedException
        assertThatThrownBy(() -> restrictedBillingService.activatePro(jwtUserA, new ActivateProRequest(30)))
                .isInstanceOf(AccessDeniedException.class);

        // Usuario FREE nao pode entrar em PAST_DUE e cancel em FREE nao cria estado CANCELED inconsistente
        assertThatThrownBy(() -> billingService.markPastDue(10L))
                .isInstanceOf(BusinessRuleException.class);
        SubscriptionStatusResponse untouched = billingService.cancelSubscription(jwtUserA);
        assertThat(untouched.status()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(storedSubscription.get()).isNull();

        // Ativa PRO por 30 dias
        SubscriptionStatusResponse pro = billingService.activateProForUser(10L, 30);
        assertThat(pro.tier()).isEqualTo(PlanTier.PRO);
        assertThat(pro.effectiveTier()).isEqualTo(PlanTier.PRO);
        assertThat(pro.usage().recipesLimit()).isNull();

        // Consome acima do limite FREE (2) enquanto PRO ativo
        billingService.consumeQuota(10L, BillingResource.RECIPE_GENERATION);
        billingService.consumeQuota(10L, BillingResource.RECIPE_GENERATION);
        billingService.consumeQuota(10L, BillingResource.RECIPE_GENERATION);

        // Marca inadimplencia (PAST_DUE) -> carencia de 3 dias (ate 2026-12-06T12:00:00Z)
        SubscriptionStatusResponse pastDue = billingService.markPastDue(10L);
        assertThat(pastDue.status()).isEqualTo(SubscriptionStatus.PAST_DUE);
        assertThat(pastDue.inGracePeriod()).isTrue();
        assertThat(pastDue.effectiveTier()).isEqualTo(PlanTier.PRO);
        assertThat(pastDue.gracePeriodEndsAt()).isEqualTo(OffsetDateTime.parse("2026-12-06T12:00:00Z"));

        // Chamada idempotente posterior de markPastDue nao estende indefinidamente a carencia
        currentInstant.set(Instant.parse("2026-12-05T12:00:00Z"));
        SubscriptionStatusResponse repeatedPastDue = billingService.markPastDue(10L);
        assertThat(repeatedPastDue.gracePeriodEndsAt()).isEqualTo(OffsetDateTime.parse("2026-12-06T12:00:00Z"));

        // Limite exato da carencia (!now.isAfter(gracePeriodEndsAt)): ainda PRO
        currentInstant.set(Instant.parse("2026-12-06T12:00:00Z"));
        assertThat(billingService.getSubscriptionStatus(jwtUserA).inGracePeriod()).isTrue();
        billingService.consumeQuota(10L, BillingResource.RECIPE_GENERATION);

        // 1 segundo depois expira a carencia e rebaixa efetivamente para FREE
        currentInstant.set(Instant.parse("2026-12-06T12:00:01Z"));
        assertThat(billingService.getSubscriptionStatus(jwtUserA).effectiveTier()).isEqualTo(PlanTier.FREE);
        assertThatThrownBy(() -> billingService.consumeQuota(10L, BillingResource.RECIPE_GENERATION))
                .isInstanceOf(QuotaExceededException.class);

        // Reativa PRO por 30 dias e valida expiracao defensiva de currentPeriodEnd se nao renovado
        currentInstant.set(Instant.parse("2026-12-10T00:00:00Z"));
        billingService.activatePro(jwtUserA, new ActivateProRequest(10));
        currentInstant.set(Instant.parse("2026-12-21T00:00:00Z"));
        assertThat(billingService.getSubscriptionStatus(jwtUserA).effectiveTier()).isEqualTo(PlanTier.FREE);

        // Cancela explicitamente
        SubscriptionStatusResponse canceled = billingService.cancelSubscription(jwtUserA);
        assertThat(canceled.status()).isEqualTo(SubscriptionStatus.CANCELED);
        assertThat(canceled.effectiveTier()).isEqualTo(PlanTier.FREE);
    }
}
