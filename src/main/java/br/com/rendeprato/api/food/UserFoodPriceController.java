package br.com.rendeprato.api.food;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints autenticados para gerenciar a tabela de Precos Personalizados do usuario.
 */
@Validated
@RestController
@RequestMapping("/api/v1/users/me/food-prices")
@Tag(name = "Precos Personalizados", description = "Consulta, atualizacao em lote e reset de Precos Personalizados do usuario")
@SecurityRequirement(name = "bearerAuth")
public class UserFoodPriceController {

    private final UserFoodPriceService userFoodPriceService;

    public UserFoodPriceController(UserFoodPriceService userFoodPriceService) {
        this.userFoodPriceService = userFoodPriceService;
    }

    @GetMapping
    @Operation(summary = "Listar Precos Personalizados salvos pelo usuario autenticado")
    public List<UserFoodPriceResponse> listMyFoodPrices(@AuthenticationPrincipal Jwt jwt) {
        return userFoodPriceService.listPrices(jwt);
    }

    @PutMapping
    @Operation(summary = "Salvar ou atualizar em lote Precos Personalizados do usuario autenticado")
    public List<UserFoodPriceResponse> upsertMyFoodPrices(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpsertUserFoodPricesRequest request
    ) {
        return userFoodPriceService.upsertPrices(jwt, request);
    }

    @DeleteMapping("/{foodId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remover Preco Personalizado de um alimento especifico")
    public void deleteMyFoodPrice(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive(message = "O identificador do alimento deve ser positivo.") Long foodId
    ) {
        userFoodPriceService.deletePrice(jwt, foodId);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Resetar todos os Precos Personalizados do usuario autenticado")
    public void resetMyFoodPrices(@AuthenticationPrincipal Jwt jwt) {
        userFoodPriceService.resetAllPrices(jwt);
    }
}
