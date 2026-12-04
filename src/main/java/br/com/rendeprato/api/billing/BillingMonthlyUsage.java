package br.com.rendeprato.api.billing;

import br.com.rendeprato.api.auth.UserAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

@Entity
@Table(name = "billing_monthly_usages")
public class BillingMonthlyUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserAccount user;

    @Column(name = "year_month", nullable = false, length = 7)
    private String yearMonth;

    @Column(name = "recipes_generated", nullable = false)
    private int recipesGenerated;

    @Column(name = "flyer_extractions", nullable = false)
    private int flyerExtractions;

    @Column(name = "plans_saved", nullable = false)
    private int plansSaved;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected BillingMonthlyUsage() {
    }

    public BillingMonthlyUsage(UserAccount user, String yearMonth, OffsetDateTime now) {
        this.user = user;
        this.yearMonth = yearMonth;
        this.recipesGenerated = 0;
        this.flyerExtractions = 0;
        this.plansSaved = 0;
        this.updatedAt = now;
    }

    public int usedFor(BillingResource resource) {
        return switch (resource) {
            case RECIPE_GENERATION -> recipesGenerated;
            case FLYER_EXTRACTION -> flyerExtractions;
            case SAVED_PLAN -> plansSaved;
        };
    }

    public void incrementFor(BillingResource resource, OffsetDateTime now) {
        switch (resource) {
            case RECIPE_GENERATION -> recipesGenerated++;
            case FLYER_EXTRACTION -> flyerExtractions++;
            case SAVED_PLAN -> plansSaved++;
        }
        this.updatedAt = now;
    }

    public String getYearMonth() {
        return yearMonth;
    }

    public int getRecipesGenerated() {
        return recipesGenerated;
    }

    public int getFlyerExtractions() {
        return flyerExtractions;
    }

    public int getPlansSaved() {
        return plansSaved;
    }
}
