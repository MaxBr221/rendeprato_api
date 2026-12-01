package br.com.rendeprato.api.plan;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "weekly_plan_shares")
public class WeeklyPlanShare {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_id", nullable = false, unique = true)
    private WeeklyPlan plan;

    @Column(name = "share_token", nullable = false, unique = true, length = 64)
    private String shareToken;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected WeeklyPlanShare() {
    }

    public WeeklyPlanShare(WeeklyPlan plan, String shareToken) {
        this.plan = plan;
        this.shareToken = shareToken;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public Long getId() {
        return id;
    }

    public WeeklyPlan getPlan() {
        return plan;
    }

    public String getShareToken() {
        return shareToken;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
