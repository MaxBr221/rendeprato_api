package br.com.rendeprato.api.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Payload de autenticacao por e-mail e senha.
 */
public record LoginRequest(
        @NotBlank(message = "Informe o e-mail.")
        @Email(message = "Informe um e-mail valido.")
        @Size(max = 180, message = "O e-mail deve ter no maximo 180 caracteres.")
        String email,

        @NotBlank(message = "Informe a senha.")
        @Size(max = 72, message = "A senha deve ter no maximo 72 caracteres.")
        String password
) {
}
