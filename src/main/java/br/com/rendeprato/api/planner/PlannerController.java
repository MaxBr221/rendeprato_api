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
@Tag(name = "Planejador", description = "Simulacao deterministica de cesta e lista de compras dentro do orcamento")
public class PlannerController {

    private final ShoppingBasketOptimizerService optimizerService;

    public PlannerController(ShoppingBasketOptimizerService optimizerService) {
        this.optimizerService = optimizerService;
    }

    @PostMapping("/simulate")
    @Operation(summary = "Simula uma cesta semanal saudavel otimizada para o orcamento informado")
    public PlanSimulationResponse simulate(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody PlanSimulationRequest request
    ) {
        return jwt == null
                ? optimizerService.simulate(request)
                : optimizerService.simulateForPrincipal(request, jwt);
    }
}
