package br.com.rendeprato.api.config;

import br.com.rendeprato.api.common.RateLimitService;
import br.com.rendeprato.api.common.RateLimitService.RateLimitDecision;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Filtro HTTP que aplica Rate Limiting em rotas publicas (por IP) e rotas de IA/Gemini (por usuario).
 */
public class RateLimitingFilter extends OncePerRequestFilter {

    private final RateLimitService rateLimitService;
    private final RateLimitProperties properties;
    private final ObjectMapper objectMapper;

    public RateLimitingFilter(
            RateLimitService rateLimitService,
            RateLimitProperties properties,
            ObjectMapper objectMapper
    ) {
        this.rateLimitService = rateLimitService;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (!properties.enabled() || HttpMethod.OPTIONS.matches(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        RoutePolicy policy = resolvePolicy(request);
        if (policy == null) {
            filterChain.doFilter(request, response);
            return;
        }

        RateLimitDecision decision = rateLimitService.tryConsume(
                policy.bucketKey(),
                policy.maxRequests(),
                properties.windowSeconds(),
                properties.maxBuckets());

        response.setHeader("X-RateLimit-Limit", String.valueOf(policy.maxRequests()));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(decision.remaining()));

        if (!decision.allowed()) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", String.valueOf(decision.retryAfterSeconds()));
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());

            ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Limite de requisicoes excedido. Tente novamente em " + decision.retryAfterSeconds() + "s.");
            problem.setTitle("Limite de requisicoes excedido");
            String uri = request.getRequestURI();
            if (uri != null && !uri.isBlank()) {
                try {
                    problem.setInstance(URI.create(uri));
                } catch (IllegalArgumentException ignored) {
                    // Ignora URI malformada mantendo resposta 429 ProblemDetail valida.
                }
            }

            objectMapper.writeValue(response.getWriter(), problem);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private RoutePolicy resolvePolicy(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();

        if (HttpMethod.POST.matches(method) && (isRecipeGenerationPath(path) || "/api/v1/flyer/extract".equals(path))) {
            String userOrIp = resolveAuthenticatedSubjectOrIp(request);
            return new RoutePolicy("ai:" + userOrIp, properties.aiMaxRequests());
        }

        if (isPublicProtectedPath(path, method)) {
            return new RoutePolicy("public:" + resolveClientIp(request), properties.publicMaxRequests());
        }

        return null;
    }

    private boolean isRecipeGenerationPath(String path) {
        return path.startsWith("/api/v1/plans/") && path.endsWith("/recipe");
    }

    private boolean isPublicProtectedPath(String path, String method) {
        if (HttpMethod.POST.matches(method)
                && (path.startsWith("/api/v1/planner/") || path.startsWith("/api/v1/auth/"))) {
            return true;
        }
        return HttpMethod.GET.matches(method) && path.startsWith("/api/v1/shared/");
    }

    private String resolveAuthenticatedSubjectOrIp(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof Jwt jwt
                && jwt.getSubject() != null && !jwt.getSubject().isBlank()) {
            return "user:" + jwt.getSubject();
        }
        return "ip:" + resolveClientIp(request);
    }

    private String resolveClientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        return (remoteAddr != null && !remoteAddr.isBlank()) ? remoteAddr : "unknown";
    }

    private record RoutePolicy(String bucketKey, int maxRequests) {
    }
}
