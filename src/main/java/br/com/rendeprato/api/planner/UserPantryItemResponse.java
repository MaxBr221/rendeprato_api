package br.com.rendeprato.api.planner;

import br.com.rendeprato.api.food.FoodCategory;
import br.com.rendeprato.api.food.FoodItem;
import java.time.OffsetDateTime;

/**
 * Representacao de um item salvo na Despensa do usuario autenticado.
 */
public record UserPantryItemResponse(
        Long foodId,
        String foodName,
        FoodCategory category,
        String unitLabel,
        Integer unitGrams,
        Integer availableGrams,
        OffsetDateTime updatedAt
) {

    public static UserPantryItemResponse from(UserPantryItem entity) {
        FoodItem food = entity.getFood();
        return new UserPantryItemResponse(
                food.getId(),
                food.getName(),
                food.getCategory(),
                food.getUnitLabel(),
                food.getUnitGrams(),
                entity.getAvailableGrams(),
                entity.getUpdatedAt()
        );
    }
}
