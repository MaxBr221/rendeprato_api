package br.com.rendeprato.api.auth;

/**
 * Resposta de autenticacao contendo par de access/refresh tokens e dados do usuario.
 */
public record AuthTokenResponse(
        String tokenType,
        String accessToken,
        String refreshToken,
        long expiresInSeconds,
        UserProfileResponse user
) {

    public static AuthTokenResponse bearer(
            String accessToken,
            String refreshToken,
            long expiresInSeconds,
            UserProfileResponse user
    ) {
        return new AuthTokenResponse("Bearer", accessToken, refreshToken, expiresInSeconds, user);
    }
}
