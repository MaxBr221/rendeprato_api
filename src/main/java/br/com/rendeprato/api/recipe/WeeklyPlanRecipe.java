package br.com.rendeprato.api.recipe;

import br.com.rendeprato.api.plan.WeeklyPlan;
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
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Roteiro Culinario validado e persistido em cache por Plano Semanal e modo.
 */
@Entity
@Table(
        name = "weekly_plan_recipes",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_weekly_plan_recipes_plan_mode",
                columnNames = {"plan_id", "mode"}
        )
)
public class WeeklyPlanRecipe {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_id", nullable = false)
    private WeeklyPlan plan;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private RecipeMode mode;

    @Column(name = "model_name", nullable = false, length = 80)
    private String modelName;

    @Column(name = "content_json", nullable = false, columnDefinition = "TEXT")
    private String contentJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected WeeklyPlanRecipe() {
    }

    public WeeklyPlanRecipe(WeeklyPlan plan, RecipeMode mode, String modelName, String contentJson) {
        this.plan = plan;
        this.mode = mode;
        this.modelName = modelName;
        this.contentJson = contentJson;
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

    public void updateRecipe(String newModelName, String newContentJson) {
        this.modelName = newModelName;
        this.contentJson = newContentJson;
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public Long getId() {
        return id;
    }

    public WeeklyPlan getPlan() {
        return plan;
    }

    public RecipeMode getMode() {
        return mode;
    }

    public String getModelName() {
        return modelName;
    }

    public String getContentJson() {
        return contentJson;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
