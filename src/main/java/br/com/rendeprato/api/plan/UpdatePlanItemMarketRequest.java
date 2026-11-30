package br.com.rendeprato.api.plan;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.math.BigDecimal;

/**
 * Atualizacao parcial de um item no Modo Mercado (checklist de carrinho, preco real de prateleira e quantidade).
 */
public record UpdatePlanItemMarketRequest(
        @Schema(description = "Marca ou desmarca o item como ja colocado no carrinho")
        Boolean checked,

        @Schema(description = "Novo preco unitario real observado na prateleira em Reais (R$)")
        @DecimalMin(value = "0.01", message = "O preco unitario deve ser maior que zero.")
        @DecimalMax(value = "5000.00", message = "O preco unitario deve ser de no maximo R$ 5000,00.")
        @Digits(integer = 8, fraction = 2, message = "O preco unitario deve ter no maximo 2 casas decimais.")
        BigDecimal unitPriceBrl,

        @Schema(description = "Nova quantidade em unidades comerciais inteiras")
        @Min(value = 1, message = "A quantidade deve ser de pelo menos 1 unidade.")
        @Max(value = 20, message = "A quantidade deve ser de no maximo 20 unidades.")
        Integer quantity,

        @Schema(description = "Quando unitPriceBrl for informado, sincroniza tambem como Preco Personalizado padrao do usuario (padrao true)")
        Boolean saveAsCustomPrice
) {
}
