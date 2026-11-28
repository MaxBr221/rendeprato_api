package br.com.rendeprato.api.auth;

import br.com.rendeprato.api.common.UnauthorizedException;
import java.util.Optional;
import java.util.function.Function;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consulta, validacao de sessao e atualizacao do perfil do usuario autenticado.
 */
@Service
public class UserProfileService {

    private final UserAccountRepository userAccountRepository;

    public UserProfileService(UserAccountRepository userAccountRepository) {
        this.userAccountRepository = userAccountRepository;
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(Jwt jwt) {
        return UserProfileResponse.from(requireActiveUser(jwt));
    }

    @Transactional
    public UserProfileResponse updateProfile(Jwt jwt, UpdateUserProfileRequest request) {
        UserAccount user = requireActiveUser(jwt);
        user.updateProfile(
                request.name(),
                request.defaultWeeklyBudgetBrl(),
                request.defaultGoal(),
                request.defaultDailyProteinTargetGrams(),
                request.defaultExcludedTags()
        );
        return UserProfileResponse.from(user);
    }

    @Transactional(readOnly = true)
    public UserAccount requireActiveUser(Jwt jwt) {
        return loadActiveUser(jwt, userAccountRepository::findById);
    }

    @Transactional
    public UserAccount requireActiveUserForUpdate(Jwt jwt) {
        return loadActiveUser(jwt, userAccountRepository::findByIdForUpdate);
    }

    private UserAccount loadActiveUser(Jwt jwt, Function<Long, Optional<UserAccount>> loader) {
        Long userId = extractUserId(jwt);
        UserAccount user = loader.apply(userId)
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
