# Spec — BACK-012: Rate Limiting e Proteção de Endpoints Públicos/IA

## Objetivo
Proteger rotas públicas/anônimas e rotas que consomem a Gemini API contra abuso e estouro de custo, aplicando limites configuráveis por janela de tempo com chave por IP (rotas públicas) e por usuário autenticado (`JWT subject` nas rotas de IA, com fallback para IP), retornando HTTP `429 Too Many Requests` em formato RFC 7807 `ProblemDetail`.

## Decisões de Arquitetura
1. **Propriedades Configuráveis (`RateLimitProperties` em `config/`, prefixo `rendeprato.rate-limit`):**
   - `enabled` (`boolean`, padrão `true`)
   - `windowSeconds` (`int`, padrão `60`)
   - `publicMaxRequests` (`int`, padrão `30`) — cobre `POST /api/v1/planner/**`, `GET /api/v1/shared/**`, `POST /api/v1/auth/**`
   - `aiMaxRequests` (`int`, padrão `10`) — cobre `POST /api/v1/plans/*/recipe` e `POST /api/v1/flyer/extract`
   - `maxBuckets` (`int`, padrão `10000`) — limite de segurança para evitar crescimento ilimitado do mapa em memória (evicção de janelas expiradas).
2. **Motor In-Memory Determinístico (`RateLimitService` em `common/`):**
   - Janela fixa thread-safe em `ConcurrentHashMap<String, CounterWindow>` com `Clock` injetável (`Clock.systemUTC()` em produção, `Clock.fixed` / mutável em testes).
   - Retorna `RateLimitDecision(boolean allowed, int remaining, long retryAfterSeconds)`.
   - Limpeza periódica / sob demanda de buckets expirados quando o mapa atinge o limite configurado.
3. **Filtro HTTP (`RateLimitingFilter extends OncePerRequestFilter`):**
   - Registrado na `SecurityFilterChain` **após** `BearerTokenAuthenticationFilter` (`addFilterAfter(..., BearerTokenAuthenticationFilter.class)`), garantindo que `SecurityContextHolder` já tenha o `Jwt` decodificado para identificar o `userId` (`jwt.getSubject()`) nas rotas de IA, enquanto rotas públicas/anônimas usam `request.getRemoteAddr()` (evitando spoofing de `X-Forwarded-For`; em produção atrás de proxy confiável usa-se `server.forward-headers-strategy`).
   - Para requisições permitidas: adiciona `X-RateLimit-Remaining` e `X-RateLimit-Limit`.
   - Para requisições bloqueadas: retorna HTTP `429` (`application/problem+json` `ProblemDetail` via `ObjectMapper`), `Retry-After` (em segundos) e `X-RateLimit-Remaining: 0`.
   - Ignora `OPTIONS` (preflight CORS) e rotas administrativas/estáticas (`/actuator/**`, `/swagger-ui/**`, `/v3/api-docs/**`).

## Seams de Teste (TDD)
1. **Unitário (`RateLimitServiceTest`):**
   - Libera exatamente até o limite (`publicMaxRequests` / `aiMaxRequests`), bloqueia a requisição `N+1` com `retryAfterSeconds > 0`, e volta a liberar após a virada da janela via `Clock` controlado.
   - Isolamento de chaves distintas (IPs diferentes ou usuários diferentes não interferem entre si).
2. **Integração HTTP (`RateLimitingIntegrationTest`):**
   - Usa `@TestPropertySource(properties = { "rendeprato.rate-limit.public-max-requests=3", "rendeprato.rate-limit.ai-max-requests=2", "rendeprato.rate-limit.window-seconds=60" })`.
   - Rota pública (`POST /api/v1/planner/simulate`) permite 3 chamadas (`200 OK` com `X-RateLimit-Remaining`) e bloqueia a 4ª com `429 ProblemDetail` + `Retry-After`.
   - Rota de IA (`POST /api/v1/flyer/extract`) permite 2 chamadas por usuário autenticado e bloqueia a 3ª com `429 ProblemDetail`, enquanto outro usuário autenticado ainda consegue chamar dentro da própria cota.
