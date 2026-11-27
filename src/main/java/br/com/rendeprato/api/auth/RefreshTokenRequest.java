package br.com.rendeprato.api.auth;

import jakarta.validation.constraints.NotBlank;

/**
 * Payload contendo o refresh token opaco para renovacao ou logout.
 */
public record RefreshTokenRequest(
        @NotBlank(message = "Informe o refresh token.")
        String refreshToken
) {
}
