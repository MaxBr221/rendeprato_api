package br.com.rendeprato.api.food;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Representacao de um Preco Personalizado salvo pelo usuario autenticado.
 */
public record UserFoodPriceResponse(
        Long foodId,
        String foodName,
        String unitLabel,
        BigDecimal defaultPriceBrl,
        BigDecimal customPriceBrl,
        OffsetDateTime updatedAt
) {

    public static UserFoodPriceResponse from(UserFoodPrice userFoodPrice) {
        FoodItem food = userFoodPrice.getFood();
        return new UserFoodPriceResponse(
                food.getId(),
                food.getName(),
                food.getUnitLabel(),
                food.getDefaultPriceBrl(),
                userFoodPrice.getPriceBrl(),
                userFoodPrice.getUpdatedAt()
        );
    }
}
