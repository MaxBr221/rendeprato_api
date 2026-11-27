package br.com.rendeprato.api.auth;

import br.com.rendeprato.api.common.ConflictException;
import br.com.rendeprato.api.common.UnauthorizedException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

/**
 * Fluxos de cadastro, login, rotacao de refresh token e encerramento de sessao.
 */
@Service
public class AuthService {

    private final UserAccountRepository userAccountRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final String dummyPasswordHash;

    public AuthService(
            UserAccountRepository userAccountRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService
    ) {
        this.userAccountRepository = userAccountRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.dummyPasswordHash = passwordEncoder.encode("rendeprato-timing-padding-secret");
    }

    @Transactional
    public AuthTokenResponse register(RegisterRequest request) {
        String normalizedEmail = UserAccount.normalizeEmail(request.email());
        if (userAccountRepository.existsByEmail(normalizedEmail)) {
            throw new ConflictException("Ja existe uma conta cadastrada com este e-mail.");
        }

        UserAccount createdUser = new UserAccount(
                request.name(),
                normalizedEmail,
                passwordEncoder.encode(request.password()),
                UserRole.USER
        );

        UserAccount savedUser;
        try {
            savedUser = userAccountRepository.saveAndFlush(createdUser);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Ja existe uma conta cadastrada com este e-mail.");
        }
        return issueTokenPair(savedUser);
    }

    @Transactional
    public AuthTokenResponse login(LoginRequest request) {
        String normalizedEmail = UserAccount.normalizeEmail(request.email());
        UserAccount user = userAccountRepository.findByEmail(normalizedEmail).orElse(null);

        String hashToVerify = user != null ? user.getPasswordHash() : dummyPasswordHash;
        boolean passwordMatches = passwordEncoder.matches(request.password(), hashToVerify);

        if (user == null || !user.isActive() || !passwordMatches) {
            throw new UnauthorizedException("E-mail ou senha invalidos.");
        }

        return issueTokenPair(user);
    }

    /**
     * Rotaciona o refresh token sob lock pessimista e revoga toda a sessao em caso de reuso.
     * noRollbackFor preserva a revogacao em banco mesmo ao lancar HTTP 401.
     */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthTokenResponse refresh(RefreshTokenRequest request) {
        String tokenHash = jwtTokenService.hashRefreshToken(request.refreshToken().trim());
        RefreshToken storedToken = refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(() -> new UnauthorizedException("Refresh token invalido."));

        UserAccount user = storedToken.getUser();
        if (storedToken.isRevoked()) {
            refreshTokenRepository.revokeAllActiveByUserId(user.getId());
            throw new UnauthorizedException("Refresh token reutilizado. Sessao revogada.");
        }

        OffsetDateTime now = jwtTokenService.nowUtc();
        if (storedToken.isExpired(now) || !user.isActive()) {
            storedToken.revoke();
            throw new UnauthorizedException("Refresh token expirado ou usuario inativo.");
        }

        storedToken.revoke();
        return issueTokenPair(user);
    }

    @Transactional
    public void logout(RefreshTokenRequest request) {
        String tokenHash = jwtTokenService.hashRefreshToken(request.refreshToken().trim());
        refreshTokenRepository.findByTokenHash(tokenHash)
                .ifPresent(RefreshToken::revoke);
    }

    private AuthTokenResponse issueTokenPair(UserAccount user) {
        OffsetDateTime now = jwtTokenService.nowUtc();
        String accessToken = jwtTokenService.generateAccessToken(user);
        String rawRefreshToken = jwtTokenService.generateOpaqueRefreshToken();
        RefreshToken refreshToken = new RefreshToken(
                user,
                jwtTokenService.hashRefreshToken(rawRefreshToken),
                jwtTokenService.calculateRefreshTokenExpiration(now)
        );
        refreshTokenRepository.save(refreshToken);

        return AuthTokenResponse.bearer(
                accessToken,
                rawRefreshToken,
                jwtTokenService.accessTokenExpirationSeconds(),
                UserProfileResponse.from(user)
        );
    }
}
