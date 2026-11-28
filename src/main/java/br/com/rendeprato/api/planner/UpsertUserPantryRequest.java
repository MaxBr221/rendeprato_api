package br.com.rendeprato.api.planner;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Payload de criacao ou atualizacao em lote de itens da Despensa do usuario autenticado.
 */
public record UpsertUserPantryRequest(
        @NotEmpty(message = "Informe ao menos um item na despensa.")
        @Size(max = 200, message = "O lote da despensa suporta no maximo 200 itens por requisicao.")
        List<@Valid @NotNull(message = "Item da despensa nao pode ser nulo.") PantryItemRequest> items
) {
}
