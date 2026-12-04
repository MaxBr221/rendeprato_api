package br.com.rendeprato.api.billing;

import br.com.rendeprato.api.auth.UserAccount;
import br.com.rendeprato.api.auth.UserAccountRepository;
import br.com.rendeprato.api.auth.UserProfileService;
import br.com.rendeprato.api.auth.UserRole;
import br.com.rendeprato.api.billing.SubscriptionStatusResponse.MonthlyUsageSummary;
import br.com.rendeprato.api.common.QuotaExceededException;
import br.com.rendeprato.api.common.ResourceNotFoundException;
import br.com.rendeprato.api.common.UnauthorizedException;
import br.com.rendeprato.api.config.BillingProperties;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.function.Consumer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gerenciamento de Assinatura (FREE vs PRO, periodo de carencia) e Cota Mensal por usuario.
 */
@Service
public class BillingService {

    private static final int DEFAULT_PRO_CYCLE_DAYS = 30;
    private static final DateTimeFormatter YEAR_MONTH_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM");

    private final UserSubscriptionRepository subscriptionRepository;
    private final BillingMonthlyUsageRepository usageRepository;
    private final UserAccountRepository userAccountRepository;
    private final UserProfileService userProfileService;
    private final BillingProperties billingProperties;
    private final Clock clock;

    @Autowired
    public BillingService(
            UserSubscriptionRepository subscriptionRepository,
            BillingMonthlyUsageRepository usageRepository,
            UserAccountRepository userAccountRepository,
            UserProfileService userProfileService,
            BillingProperties billingProperties
    ) {
        this(
                subscriptionRepository,
                usageRepository,
                userAccountRepository,
                userProfileService,
                billingProperties,
                Clock.systemUTC());
    }

    public BillingService(
            UserSubscriptionRepository subscriptionRepository,
            BillingMonthlyUsageRepository usageRepository,
            UserAccountRepository userAccountRepository,
            UserProfileService userProfileService,
            BillingProperties billingProperties,
            Clock clock
    ) {
        this.subscriptionRepository = subscriptionRepository;
        this.usageRepository = usageRepository;
        this.userAccountRepository = userAccountRepository;
        this.userProfileService = userProfileService;
        this.billingProperties = billingProperties;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public SubscriptionStatusResponse getSubscriptionStatus(Jwt jwt) {
        UserAccount user = userProfileService.requireActiveUser(jwt);
        OffsetDateTime now = OffsetDateTime.now(clock);
        String ym = yearMonth(now);

        Optional<UserSubscription> subOpt = subscriptionRepository.findByUserId(user.getId());
        BillingMonthlyUsage usage = usageRepository.findByUserIdAndYearMonth(user.getId(), ym).orElse(null);

        return toStatusResponse(subOpt.orElse(null), usage, now, ym);
    }

    @Transactional
    public SubscriptionStatusResponse activatePro(Jwt jwt, ActivateProRequest request) {
        UserAccount lockedUser = userProfileService.requireActiveUserForUpdate(jwt);
        if (!billingProperties.allowSelfServiceProActivation() && lockedUser.getRole() != UserRole.ADMIN) {
            throw new AccessDeniedException(
                    "Ativacao direta do plano PRO restrita a administradores ou gateway de pagamento.");
        }
        int cycleDays = (request != null && request.cycleDays() != null)
                ? request.cycleDays()
                : DEFAULT_PRO_CYCLE_DAYS;
        OffsetDateTime now = OffsetDateTime.now(clock);
        return mutateSubscription(lockedUser, sub -> sub.activatePro(now, cycleDays), now);
    }

    @Transactional
    public SubscriptionStatusResponse activateProForUser(Long userId, int cycleDays) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        UserAccount lockedUser = requireActiveUserForUpdate(userId);
        return mutateSubscription(lockedUser, sub -> sub.activatePro(now, cycleDays), now);
    }

    @Transactional
    public SubscriptionStatusResponse markPastDue(Long userId) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        UserAccount lockedUser = requireActiveUserForUpdate(userId);
        return mutateSubscription(
                lockedUser,
                sub -> sub.markPastDue(now, billingProperties.proGracePeriodDays()),
                now);
    }

    @Transactional
    public boolean markPastDueIfProForUser(Long userId) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        Optional<UserAccount> userOpt = userAccountRepository.findByIdForUpdate(userId);
        if (userOpt.isEmpty() || !userOpt.get().isActive()) {
            return false;
        }
        Optional<UserSubscription> subOpt = subscriptionRepository.findByUserIdForUpdate(userId);
        if (subOpt.isEmpty()) {
            return false;
        }
        UserSubscription sub = subOpt.get();
        if (sub.getTier() != PlanTier.PRO || sub.getStatus() == SubscriptionStatus.CANCELED) {
            return false;
        }
        sub.markPastDue(now, billingProperties.proGracePeriodDays());
        subscriptionRepository.saveAndFlush(sub);
        return true;
    }

    @Transactional
    public SubscriptionStatusResponse cancelSubscription(Jwt jwt) {
        UserAccount lockedUser = userProfileService.requireActiveUserForUpdate(jwt);
        return cancelLockedUser(lockedUser);
    }

    @Transactional
    public SubscriptionStatusResponse cancelForUser(Long userId) {
        UserAccount lockedUser = requireActiveUserForUpdate(userId);
        return cancelLockedUser(lockedUser);
    }

    @Transactional(readOnly = true)
    public void assertQuotaAvailable(Long userId, BillingResource resource) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        PlanTier effectiveTier = resolveEffectiveTier(subscriptionRepository.findByUserId(userId).orElse(null), now);
        if (effectiveTier == PlanTier.PRO) {
            return;
        }
        int limit = freeLimitFor(resource);
        BillingMonthlyUsage usage = usageRepository.findByUserIdAndYearMonth(userId, yearMonth(now)).orElse(null);
        int used = usage != null ? usage.usedFor(resource) : 0;
        if (used >= limit) {
            throw buildQuotaExceeded(resource, used, limit);
        }
    }

    @Transactional
    public void consumeQuota(Long userId, BillingResource resource) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        UserAccount lockedUser = requireActiveUserForUpdate(userId);
        String ym = yearMonth(now);

        UserSubscription sub = subscriptionRepository.findByUserIdForUpdate(userId).orElse(null);
        PlanTier effectiveTier = resolveEffectiveTier(sub, now);

        BillingMonthlyUsage usage = usageRepository.findByUserIdAndYearMonthForUpdate(userId, ym)
                .orElseGet(() -> new BillingMonthlyUsage(lockedUser, ym, now));

        int used = usage.usedFor(resource);
        if (effectiveTier == PlanTier.FREE) {
            int limit = freeLimitFor(resource);
            if (used >= limit) {
                throw buildQuotaExceeded(resource, used, limit);
            }
        }

        usage.incrementFor(resource, now);
        usageRepository.saveAndFlush(usage);
    }

    private SubscriptionStatusResponse cancelLockedUser(UserAccount lockedUser) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        String ym = yearMonth(now);
        Optional<UserSubscription> existingOpt = subscriptionRepository.findByUserIdForUpdate(lockedUser.getId());
        if (existingOpt.isEmpty() || existingOpt.get().getTier() != PlanTier.PRO) {
            BillingMonthlyUsage usage = usageRepository.findByUserIdAndYearMonth(lockedUser.getId(), ym).orElse(null);
            return toStatusResponse(existingOpt.orElse(null), usage, now, ym);
        }
        UserSubscription sub = existingOpt.get();
        sub.cancel(now);
        UserSubscription saved = subscriptionRepository.saveAndFlush(sub);
        BillingMonthlyUsage usage = usageRepository.findByUserIdAndYearMonth(lockedUser.getId(), ym).orElse(null);
        return toStatusResponse(saved, usage, now, ym);
    }

    private SubscriptionStatusResponse mutateSubscription(
            UserAccount lockedUser,
            Consumer<UserSubscription> mutator,
            OffsetDateTime now
    ) {
        String ym = yearMonth(now);
        UserSubscription sub = subscriptionRepository.findByUserIdForUpdate(lockedUser.getId())
                .orElseGet(() -> new UserSubscription(lockedUser, now));
        mutator.accept(sub);
        UserSubscription saved = subscriptionRepository.saveAndFlush(sub);
        BillingMonthlyUsage usage = usageRepository.findByUserIdAndYearMonth(lockedUser.getId(), ym).orElse(null);
        return toStatusResponse(saved, usage, now, ym);
    }

    private UserAccount requireActiveUserForUpdate(Long userId) {
        UserAccount user = userAccountRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario nao encontrado: " + userId));
        if (!user.isActive()) {
            throw new UnauthorizedException("Usuario inativo.");
        }
        return user;
    }

    private PlanTier resolveEffectiveTier(UserSubscription sub, OffsetDateTime now) {
        return sub == null ? PlanTier.FREE : sub.effectiveTier(now);
    }

    private int freeLimitFor(BillingResource resource) {
        return switch (resource) {
            case RECIPE_GENERATION -> billingProperties.freeRecipesPerMonth();
            case FLYER_EXTRACTION -> billingProperties.freeFlyerExtractionsPerMonth();
            case SAVED_PLAN -> billingProperties.freeSavedPlansPerMonth();
        };
    }

    private QuotaExceededException buildQuotaExceeded(BillingResource resource, int used, int limit) {
        return new QuotaExceededException(
                "Voce atingiu a cota mensal gratuita para " + resource.label()
                        + " (" + used + "/" + limit + "). Assine o plano PRO para acesso ilimitado.",
                "QUOTA_EXCEEDED",
                resource.name(),
                used,
                limit,
                PlanTier.FREE.name());
    }

    private SubscriptionStatusResponse toStatusResponse(
            UserSubscription sub,
            BillingMonthlyUsage usage,
            OffsetDateTime now,
            String ym
    ) {
        PlanTier tier = sub != null ? sub.getTier() : PlanTier.FREE;
        SubscriptionStatus status = sub != null ? sub.getStatus() : SubscriptionStatus.ACTIVE;
        PlanTier effectiveTier = resolveEffectiveTier(sub, now);
        boolean inGrace = sub != null && sub.isInGracePeriod(now);

        Integer recipeLimit = effectiveTier == PlanTier.PRO ? null : billingProperties.freeRecipesPerMonth();
        Integer flyerLimit = effectiveTier == PlanTier.PRO ? null : billingProperties.freeFlyerExtractionsPerMonth();
        Integer planLimit = effectiveTier == PlanTier.PRO ? null : billingProperties.freeSavedPlansPerMonth();

        MonthlyUsageSummary summary = new MonthlyUsageSummary(
                usage != null ? usage.getRecipesGenerated() : 0,
                recipeLimit,
                usage != null ? usage.getFlyerExtractions() : 0,
                flyerLimit,
                usage != null ? usage.getPlansSaved() : 0,
                planLimit);

        return new SubscriptionStatusResponse(
                tier,
                effectiveTier,
                status,
                inGrace,
                sub != null ? sub.getCurrentPeriodEnd() : null,
                sub != null ? sub.getGracePeriodEndsAt() : null,
                ym,
                summary);
    }

    private String yearMonth(OffsetDateTime now) {
        return now.withOffsetSameInstant(ZoneOffset.UTC).format(YEAR_MONTH_FORMATTER);
    }
}
