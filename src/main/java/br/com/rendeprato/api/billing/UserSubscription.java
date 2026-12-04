package br.com.rendeprato.api.billing;

import br.com.rendeprato.api.auth.UserAccount;
import br.com.rendeprato.api.common.BusinessRuleException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;

@Entity
@Table(name = "user_subscriptions")
public class UserSubscription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private UserAccount user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private PlanTier tier;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private SubscriptionStatus status;

    @Column(name = "current_period_start")
    private OffsetDateTime currentPeriodStart;

    @Column(name = "current_period_end")
    private OffsetDateTime currentPeriodEnd;

    @Column(name = "grace_period_ends_at")
    private OffsetDateTime gracePeriodEndsAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected UserSubscription() {
    }

    public UserSubscription(UserAccount user, OffsetDateTime now) {
        this.user = user;
        this.tier = PlanTier.FREE;
        this.status = SubscriptionStatus.ACTIVE;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void activatePro(OffsetDateTime now, int cycleDays) {
        int safeDays = Math.max(1, cycleDays);
        OffsetDateTime renewalAnchor = (this.tier == PlanTier.PRO
                && this.status == SubscriptionStatus.ACTIVE
                && this.currentPeriodEnd != null
                && this.currentPeriodEnd.isAfter(now))
                ? this.currentPeriodEnd
                : now;
        this.tier = PlanTier.PRO;
        this.status = SubscriptionStatus.ACTIVE;
        if (this.currentPeriodStart == null || renewalAnchor.equals(now)) {
            this.currentPeriodStart = now;
        }
        this.currentPeriodEnd = renewalAnchor.plus(safeDays, ChronoUnit.DAYS);
        this.gracePeriodEndsAt = null;
        this.updatedAt = now;
    }

    public void markPastDue(OffsetDateTime now, int gracePeriodDays) {
        if (this.tier != PlanTier.PRO || this.status == SubscriptionStatus.CANCELED) {
            throw new BusinessRuleException("Apenas assinaturas PRO ativas podem entrar em periodo de carencia.");
        }
        if (this.status != SubscriptionStatus.PAST_DUE || this.gracePeriodEndsAt == null) {
            this.gracePeriodEndsAt = now.plus(Math.max(0, gracePeriodDays), ChronoUnit.DAYS);
        }
        this.status = SubscriptionStatus.PAST_DUE;
        this.updatedAt = now;
    }

    public void cancel(OffsetDateTime now) {
        this.tier = PlanTier.FREE;
        this.status = SubscriptionStatus.CANCELED;
        this.currentPeriodEnd = null;
        this.gracePeriodEndsAt = null;
        this.updatedAt = now;
    }

    public boolean isInGracePeriod(OffsetDateTime now) {
        return tier == PlanTier.PRO
                && status == SubscriptionStatus.PAST_DUE
                && gracePeriodEndsAt != null
                && !now.isAfter(gracePeriodEndsAt);
    }

    public PlanTier effectiveTier(OffsetDateTime now) {
        if (tier != PlanTier.PRO) {
            return PlanTier.FREE;
        }
        if (status == SubscriptionStatus.ACTIVE) {
            if (currentPeriodEnd != null && now.isAfter(currentPeriodEnd)) {
                return PlanTier.FREE;
            }
            return PlanTier.PRO;
        }
        if (isInGracePeriod(now)) {
            return PlanTier.PRO;
        }
        return PlanTier.FREE;
    }

    public Long getId() {
        return id;
    }

    public UserAccount getUser() {
        return user;
    }

    public PlanTier getTier() {
        return tier;
    }

    public SubscriptionStatus getStatus() {
        return status;
    }

    public OffsetDateTime getCurrentPeriodStart() {
        return currentPeriodStart;
    }

    public OffsetDateTime getCurrentPeriodEnd() {
        return currentPeriodEnd;
    }

    public OffsetDateTime getGracePeriodEndsAt() {
        return gracePeriodEndsAt;
    }
}
