package br.com.rendeprato.api.food;

import br.com.rendeprato.api.auth.UserAccount;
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
 * Preco Personalizado salvo por um Usuario para um Alimento Compravel especifico.
 */
@Entity
@Table(
        name = "user_food_prices",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_user_food_prices_user_food",
                columnNames = {"user_id", "food_id"}
        )
)
public class UserFoodPrice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserAccount user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "food_id", nullable = false)
    private FoodItem food;

    @Column(name = "price_brl", nullable = false, precision = 10, scale = 2)
    private BigDecimal priceBrl;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected UserFoodPrice() {
    }

    public UserFoodPrice(UserAccount user, FoodItem food, BigDecimal priceBrl) {
        this.user = user;
        this.food = food;
        this.priceBrl = normalizePrice(priceBrl);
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

    public void updatePrice(BigDecimal newPriceBrl) {
        this.priceBrl = normalizePrice(newPriceBrl);
    }

    private static BigDecimal normalizePrice(BigDecimal rawPrice) {
        return rawPrice.setScale(2, RoundingMode.HALF_UP);
    }

    public Long getId() {
        return id;
    }

    public FoodItem getFood() {
        return food;
    }

    public BigDecimal getPriceBrl() {
        return priceBrl;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
