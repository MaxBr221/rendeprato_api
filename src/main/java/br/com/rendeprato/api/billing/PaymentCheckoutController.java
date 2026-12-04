package br.com.rendeprato.api.billing;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/billing/checkout")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Billing Checkout", description = "Checkout recorrente PIX e Cartao para assinatura PRO")
public class PaymentCheckoutController {

    private final PaymentCheckoutService paymentCheckoutService;

    public PaymentCheckoutController(PaymentCheckoutService paymentCheckoutService) {
        this.paymentCheckoutService = paymentCheckoutService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Inicia Checkout de Assinatura PRO (MONTHLY R$ 19,90 ou ANNUAL R$ 149,00) via PIX ou Cartao")
    public CheckoutResponse createCheckout(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateCheckoutRequest request
    ) {
        return paymentCheckoutService.createCheckout(jwt, request);
    }
}
