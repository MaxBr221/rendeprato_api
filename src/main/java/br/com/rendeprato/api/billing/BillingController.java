package br.com.rendeprato.api.billing;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/billing/subscription")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Billing", description = "Gestao de Assinatura (FREE vs PRO), carencia e Cota Mensal")
public class BillingController {

    private final BillingService billingService;

    public BillingController(BillingService billingService) {
        this.billingService = billingService;
    }

    @GetMapping
    @Operation(summary = "Consulta o status da assinatura, periodo de carencia e cota mensal do usuario")
    public SubscriptionStatusResponse getSubscriptionStatus(@AuthenticationPrincipal Jwt jwt) {
        return billingService.getSubscriptionStatus(jwt);
    }

    @PostMapping("/activate-pro")
    @Operation(summary = "Ativa ou renova a assinatura PRO do usuario (contrato preparatorio para gateway BACK-015)")
    public SubscriptionStatusResponse activatePro(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody(required = false) ActivateProRequest request
    ) {
        return billingService.activatePro(jwt, request);
    }

    @PostMapping("/cancel")
    @Operation(summary = "Cancela a assinatura PRO retornando o usuario ao plano FREE")
    public SubscriptionStatusResponse cancel(@AuthenticationPrincipal Jwt jwt) {
        return billingService.cancelSubscription(jwt);
    }
}
