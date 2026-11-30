package br.com.rendeprato.api.plan;

import br.com.rendeprato.api.auth.UserAccount;
import br.com.rendeprato.api.common.TagNormalizer;
import br.com.rendeprato.api.planner.GoalType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.TreeSet;

/**
 * Plano Semanal persistido pertencente a um Usuario.
 */
@Entity
@Table(name = "weekly_plans")
public class WeeklyPlan {

    public static final String DEFAULT_TITLE = "Plano Semanal";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserAccount user;

    @Column(nullable = false, length = 120)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private WeeklyPlanStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private GoalType goal;

    @Column(name = "weekly_budget_brl", nullable = false, precision = 10, scale = 2)
    private BigDecimal weeklyBudgetBrl;

    @Column(name = "target_daily_protein_grams", nullable = false)
    private Integer targetDailyProteinGrams;

    @Column(name = "excluded_tags", nullable = false, length = 500)
    private String excludedTagsRaw = "";

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected WeeklyPlan() {
    }

    public WeeklyPlan(
            UserAccount user,
            String title,
            GoalType goal,
            BigDecimal weeklyBudgetBrl,
            Integer targetDailyProteinGrams,
            Collection<String> excludedTags
    ) {
        this.user = user;
        this.title = normalizeTitle(title);
        this.status = WeeklyPlanStatus.ACTIVE;
        this.goal = goal;
        this.weeklyBudgetBrl = weeklyBudgetBrl.setScale(2, RoundingMode.HALF_UP);
        this.targetDailyProteinGrams = targetDailyProteinGrams != null
                ? targetDailyProteinGrams
                : goal.defaultDailyProteinGrams();
        Set<String> normalized = TagNormalizer.normalize(excludedTags);
        this.excludedTagsRaw = normalized.isEmpty() ? "" : String.join(",", new TreeSet<>(normalized));
    }

    public static String normalizeTitle(String rawTitle) {
        if (rawTitle == null || rawTitle.isBlank()) {
            return DEFAULT_TITLE;
        }
        String trimmed = rawTitle.trim();
        return trimmed.length() <= 120 ? trimmed : trimmed.substring(0, 120).trim();
    }

    @PrePersist
    void onCreate() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public void changeStatus(WeeklyPlanStatus newStatus) {
        this.status = newStatus;
    }

    public void touchUpdatedAt() {
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public Set<String> getExcludedTags() {
        if (excludedTagsRaw == null || excludedTagsRaw.isBlank()) {
            return Set.of();
        }
        Set<String> tags = new LinkedHashSet<>();
        for (String part : excludedTagsRaw.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                tags.add(trimmed);
            }
        }
        return Collections.unmodifiableSet(tags);
    }

    public Long getId() {
        return id;
    }

    public UserAccount getUser() {
        return user;
    }

    public String getTitle() {
        return title;
    }

    public WeeklyPlanStatus getStatus() {
        return status;
    }

    public GoalType getGoal() {
        return goal;
    }

    public BigDecimal getWeeklyBudgetBrl() {
        return weeklyBudgetBrl;
    }

    public Integer getTargetDailyProteinGrams() {
        return targetDailyProteinGrams;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
