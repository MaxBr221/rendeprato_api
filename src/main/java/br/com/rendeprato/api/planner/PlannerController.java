package br.com.rendeprato.api.planner;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/planner")
@Tag(name = "Planejador", description = "Simulacao deterministica de cesta, lista de compras e Troca Economica em 1 clique")
public class PlannerController {

    private final ShoppingBasketOptimizerService optimizerService;
    private final BasketSwapService basketSwapService;

    public PlannerController(
            ShoppingBasketOptimizerService optimizerService,
            BasketSwapService basketSwapService
    ) {
        this.optimizerService = optimizerService;
        this.basketSwapService = basketSwapService;
    }

    @PostMapping("/simulate")
    @Operation(summary = "Simula uma cesta semanal saudavel otimizada para o orcamento informado")
    public PlanSimulationResponse simulate(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody PlanSimulationRequest request
    ) {
        return optimizerService.simulateForPrincipal(request, jwt);
    }

    @PostMapping("/substitutions")
    @Operation(summary = "Lista alternativas compativeis de Troca Economica para um alimento da cesta")
    public SubstitutionListResponse listSubstitutions(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody SubstitutionQueryRequest request
    ) {
        return basketSwapService.listSubstitutionsForPrincipal(request, jwt);
    }

    @PostMapping("/swap")
    @Operation(summary = "Aplica uma Troca Economica em 1 clique recalculando totais da cesta dentro do orcamento")
    public PlanSimulationResponse swap(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody BasketSwapRequest request
    ) {
        return basketSwapService.applySwapForPrincipal(request, jwt);
    }
}
