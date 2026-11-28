package br.com.rendeprato.api.planner;

import br.com.rendeprato.api.auth.UserAccount;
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
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Item da Despensa salvo por um Usuario para um Alimento Compravel especifico.
 */
@Entity
@Table(
        name = "user_pantry_items",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_user_pantry_items_user_food",
                columnNames = {"user_id", "food_id"}
        )
)
public class UserPantryItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserAccount user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "food_id", nullable = false)
    private FoodItem food;

    @Column(name = "available_grams", nullable = false)
    private Integer availableGrams;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected UserPantryItem() {
    }

    public UserPantryItem(UserAccount user, FoodItem food, Integer availableGrams) {
        this.user = user;
        this.food = food;
        this.availableGrams = availableGrams;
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

    public void updateAvailableGrams(Integer newAvailableGrams) {
        this.availableGrams = newAvailableGrams;
    }

    public Long getId() {
        return id;
    }

    public FoodItem getFood() {
        return food;
    }

    public Integer getAvailableGrams() {
        return availableGrams;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
