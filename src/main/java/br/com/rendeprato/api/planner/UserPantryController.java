package br.com.rendeprato.api.planner;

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
 * Endpoints autenticados para gerenciar a Despensa do usuario.
 */
@Validated
@RestController
@RequestMapping("/api/v1/users/me/pantry")
@Tag(name = "Despensa", description = "Consulta, atualizacao em lote e limpeza dos itens que o usuario ja tem em casa")
@SecurityRequirement(name = "bearerAuth")
public class UserPantryController {

    private final UserPantryService userPantryService;

    public UserPantryController(UserPantryService userPantryService) {
        this.userPantryService = userPantryService;
    }

    @GetMapping
    @Operation(summary = "Listar itens salvos na Despensa do usuario autenticado")
    public List<UserPantryItemResponse> listMyPantry(@AuthenticationPrincipal Jwt jwt) {
        return userPantryService.listItems(jwt);
    }

    @PutMapping
    @Operation(summary = "Salvar ou atualizar em lote itens da Despensa do usuario autenticado")
    public List<UserPantryItemResponse> upsertMyPantry(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpsertUserPantryRequest request
    ) {
        return userPantryService.upsertItems(jwt, request);
    }

    @DeleteMapping("/{foodId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remover um alimento especifico da Despensa")
    public void deleteMyPantryItem(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive(message = "O identificador do alimento deve ser positivo.") Long foodId
    ) {
        userPantryService.deleteItem(jwt, foodId);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Limpar todos os itens da Despensa do usuario autenticado")
    public void resetMyPantry(@AuthenticationPrincipal Jwt jwt) {
        userPantryService.resetAllItems(jwt);
    }
}
