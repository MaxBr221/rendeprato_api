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
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Item da Despensa vinculado a um Plano Semanal salvo (custo R$ 0,00, contabilizado nos macros da semana).
 */
@Entity
@Table(
        name = "plan_pantry_items",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_plan_pantry_items_plan_food",
                columnNames = {"plan_id", "food_id"}
        )
)
public class WeeklyPlanPantryItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_id", nullable = false)
    private WeeklyPlan plan;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "food_id", nullable = false)
    private FoodItem food;

    @Column(name = "available_grams", nullable = false)
    private Integer availableGrams;

    protected WeeklyPlanPantryItem() {
    }

    public WeeklyPlanPantryItem(WeeklyPlan plan, FoodItem food, Integer availableGrams) {
        this.plan = plan;
        this.food = food;
        this.availableGrams = availableGrams;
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

    public Integer getAvailableGrams() {
        return availableGrams;
    }
}
