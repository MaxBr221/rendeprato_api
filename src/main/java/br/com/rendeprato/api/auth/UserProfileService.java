package br.com.rendeprato.api.auth;

import br.com.rendeprato.api.common.UnauthorizedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consulta e atualizacao do perfil e preferencias nutricionais do usuario autenticado.
 */
@Service
public class UserProfileService {

    private final UserAccountRepository userAccountRepository;

    public UserProfileService(UserAccountRepository userAccountRepository) {
        this.userAccountRepository = userAccountRepository;
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(Jwt jwt) {
        UserAccount user = findActiveUser(extractUserId(jwt));
        return UserProfileResponse.from(user);
    }

    @Transactional
    public UserProfileResponse updateProfile(Jwt jwt, UpdateUserProfileRequest request) {
        UserAccount user = findActiveUser(extractUserId(jwt));
        user.updateProfile(
                request.name(),
                request.defaultWeeklyBudgetBrl(),
                request.defaultGoal(),
                request.defaultDailyProteinTargetGrams(),
                request.defaultExcludedTags()
        );
        return UserProfileResponse.from(user);
    }

    private UserAccount findActiveUser(Long userId) {
        UserAccount user = userAccountRepository.findById(userId)
                .orElseThrow(() -> new UnauthorizedException("Usuario autenticado nao encontrado."));
        if (!user.isActive()) {
            throw new UnauthorizedException("Conta de usuario inativa.");
        }
        return user;
    }

    private static Long extractUserId(Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null || jwt.getSubject().isBlank()) {
            throw new UnauthorizedException("Token de autenticacao invalido.");
        }
        try {
            return Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException ex) {
            throw new UnauthorizedException("Identificador do usuario no token invalido.");
        }
    }
}
