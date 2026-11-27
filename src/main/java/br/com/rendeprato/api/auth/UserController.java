package br.com.rendeprato.api.auth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints autenticados do perfil do usuario logado.
 */
@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "Perfil do Usuario", description = "Consulta e atualizacao do perfil e preferencias nutricionais")
@SecurityRequirement(name = "bearerAuth")
public class UserController {

    private final UserProfileService userProfileService;

    public UserController(UserProfileService userProfileService) {
        this.userProfileService = userProfileService;
    }

    @GetMapping("/me")
    @Operation(summary = "Consultar perfil e preferencias do usuario autenticado")
    public UserProfileResponse getMe(@AuthenticationPrincipal Jwt jwt) {
        return userProfileService.getProfile(jwt);
    }

    @PutMapping("/me")
    @Operation(summary = "Atualizar nome e preferencias nutricionais padrao do usuario autenticado")
    public UserProfileResponse updateMe(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdateUserProfileRequest request
    ) {
        return userProfileService.updateProfile(jwt, request);
    }
}
