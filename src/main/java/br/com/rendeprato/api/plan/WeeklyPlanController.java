package br.com.rendeprato.api.plan;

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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints autenticados de persistencia de Planos Semanais, historico e Modo Mercado.
 */
@Validated
@RestController
@RequestMapping("/api/v1/plans")
@Tag(name = "Planos Semanais", description = "Persistencia de cestas, historico de semanas, duplicacao e Modo Mercado")
@SecurityRequirement(name = "bearerAuth")
public class WeeklyPlanController {

    private final WeeklyPlanService weeklyPlanService;

    public WeeklyPlanController(WeeklyPlanService weeklyPlanService) {
        this.weeklyPlanService = weeklyPlanService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Salvar uma Cesta Semanal como Plano Semanal do usuario autenticado")
    public WeeklyPlanDetailResponse createPlan(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateWeeklyPlanRequest request
    ) {
        return weeklyPlanService.createPlan(jwt, request);
    }

    @GetMapping
    @Operation(summary = "Listar historico de Planos Semanais do usuario autenticado")
    public List<WeeklyPlanSummaryResponse> listPlans(@AuthenticationPrincipal Jwt jwt) {
        return weeklyPlanService.listHistory(jwt);
    }

    @GetMapping("/{planId}")
    @Operation(summary = "Consultar detalhes completos de um Plano Semanal do usuario autenticado")
    public WeeklyPlanDetailResponse getPlan(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive(message = "O identificador do plano deve ser positivo.") Long planId
    ) {
        return weeklyPlanService.getPlanDetail(jwt, planId);
    }

    @PatchMapping("/{planId}/items/{itemId}")
    @Operation(summary = "Atualizar item no Modo Mercado (checklist, preco real de gondola e quantidade)")
    public WeeklyPlanDetailResponse updateMarketItem(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive(message = "O identificador do plano deve ser positivo.") Long planId,
            @PathVariable @Positive(message = "O identificador do item deve ser positivo.") Long itemId,
            @Valid @RequestBody UpdatePlanItemMarketRequest request
    ) {
        return weeklyPlanService.updateMarketItem(jwt, planId, itemId, request);
    }

    @PatchMapping("/{planId}/status")
    @Operation(summary = "Concluir ou reabrir um Plano Semanal")
    public WeeklyPlanDetailResponse updatePlanStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive(message = "O identificador do plano deve ser positivo.") Long planId,
            @Valid @RequestBody UpdateWeeklyPlanStatusRequest request
    ) {
        return weeklyPlanService.updateStatus(jwt, planId, request);
    }

    @PostMapping("/{planId}/duplicate")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Duplicar um Plano Semanal gerando nova semana ativa com itens desmarcados")
    public WeeklyPlanDetailResponse duplicatePlan(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive(message = "O identificador do plano deve ser positivo.") Long planId,
            @Valid @RequestBody(required = false) DuplicateWeeklyPlanRequest request
    ) {
        return weeklyPlanService.duplicatePlan(jwt, planId, request);
    }

    @DeleteMapping("/{planId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Excluir um Plano Semanal do historico do usuario autenticado")
    public void deletePlan(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive(message = "O identificador do plano deve ser positivo.") Long planId
    ) {
        weeklyPlanService.deletePlan(jwt, planId);
    }
}
