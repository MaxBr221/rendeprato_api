package br.com.rendeprato.api.food;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Payload de criacao ou atualizacao em lote de Precos Personalizados do usuario.
 */
public record UpsertUserFoodPricesRequest(
        @NotEmpty(message = "Informe ao menos um item de preco personalizado.")
        @Size(max = 200, message = "O lote suporta no maximo 200 itens por requisicao.")
        List<@Valid @NotNull(message = "Item de preco nao pode ser nulo.") UserFoodPriceItemRequest> items
) {
}
