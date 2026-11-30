package br.com.rendeprato.api.plan;

import br.com.rendeprato.api.food.FoodItem;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Item de compra pertencente a um Plano Semanal com suporte a checklist e ajuste de preco no Modo Mercado.
 */
@Entity
@Table(
        name = "plan_items",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_plan_items_plan_food",
                columnNames = {"plan_id", "food_id"}
        )
)
public class WeeklyPlanItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_id", nullable = false)
    private WeeklyPlan plan;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "food_id", nullable = false)
    private FoodItem food;

    @Column(nullable = false)
    private Integer quantity;

    @Column(name = "unit_price_brl", nullable = false, precision = 10, scale = 2)
    private BigDecimal unitPriceBrl;

    @Column(nullable = false)
    private boolean checked;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected WeeklyPlanItem() {
    }

    public WeeklyPlanItem(WeeklyPlan plan, FoodItem food, Integer quantity, BigDecimal unitPriceBrl) {
        this.plan = plan;
        this.food = food;
        this.quantity = quantity;
        this.unitPriceBrl = unitPriceBrl.setScale(2, RoundingMode.HALF_UP);
        this.checked = false;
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

    public void applyMarketUpdate(Boolean newChecked, BigDecimal newUnitPriceBrl, Integer newQuantity) {
        if (newChecked != null) {
            this.checked = newChecked;
        }
        if (newUnitPriceBrl != null) {
            this.unitPriceBrl = newUnitPriceBrl.setScale(2, RoundingMode.HALF_UP);
        }
        if (newQuantity != null) {
            this.quantity = newQuantity;
        }
    }

    public BigDecimal totalPriceBrl() {
        return unitPriceBrl.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
    }

    public Long getId() {
        return id;
    }

    public WeeklyPlan getPlan() {
        return plan;
    }

    public FoodItem getFood() {
        return food;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public BigDecimal getUnitPriceBrl() {
        return unitPriceBrl;
    }

    public boolean isChecked() {
        return checked;
    }
}
