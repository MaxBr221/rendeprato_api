package br.com.rendeprato.api.recipe;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints autenticados para gerar e consultar o Roteiro Culinario de um Plano Semanal.
 */
@Validated
@RestController
@RequestMapping("/api/v1/plans/{planId}/recipe")
@Tag(name = "Roteiro Culinario", description = "Geracao com Gemini e consulta em cache de cardapio ou roteiro de marmitas do Plano Semanal")
@SecurityRequirement(name = "bearerAuth")
public class WeeklyRecipeController {

    private final WeeklyRecipeService weeklyRecipeService;

    public WeeklyRecipeController(WeeklyRecipeService weeklyRecipeService) {
        this.weeklyRecipeService = weeklyRecipeService;
    }

    @PostMapping
    @Operation(summary = "Gerar ou retornar do cache o Roteiro Culinario do Plano Semanal")
    public WeeklyRecipeResponse generateOrGetCached(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive(message = "O identificador do plano deve ser positivo.") Long planId,
            @Valid @RequestBody(required = false) GenerateRecipeRequest request
    ) {
        return weeklyRecipeService.generateOrGetCached(jwt, planId, request);
    }

    @GetMapping
    @Operation(summary = "Consultar Roteiro Culinario salvo para o Plano Semanal")
    public WeeklyRecipeResponse getCached(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive(message = "O identificador do plano deve ser positivo.") Long planId,
            @RequestParam(required = false) RecipeMode mode
    ) {
        return weeklyRecipeService.getCached(jwt, planId, mode);
    }
}
