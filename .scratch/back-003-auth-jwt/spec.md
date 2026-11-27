Status: ready-for-agent

# BACK-003: Autenticação e Cadastro de Usuários (`auth`)

## Problem Statement

Atualmente toda a API do RendePrato é aberta e não possui identidade de **Usuário**, impedindo o salvamento de **Preferências Nutricionais**, preços regionais (`BACK-004`), histórico de cestas (`BACK-007`) e o isolamento por conta exigido nas próximas entregas. Ao mesmo tempo, o posicionamento da V1 exige que visitantes continuem simulando uma **Cesta Semanal** e consultando o catálogo sem precisar criar conta na primeira tela.

## Solution

Introduzir o módulo `auth` com Spring Security stateless, cadastro com senha criptografada em `BCrypt`, login, renovação de **Sessão Autenticada** com rotação de refresh token e logout revogável, além dos endpoints de leitura e atualização do perfil e **Preferências Nutricionais** do **Usuário** autenticado — preservando integralmente o acesso anônimo às rotas públicas existentes e padronizando `401`/`403`/`409` no formato RFC 7807 `ProblemDetail`.

## User Stories

1. Como visitante sem login, quero continuar acessando `POST /api/v1/planner/simulate`, `GET /api/v1/foods/**`, `GET /api/v1/taco/**`, Swagger UI e healthcheck normalmente, para testar o planejador antes de criar conta.
2. Como novo visitante que quer salvar seus dados, quero me cadastrar informando nome, e-mail único e senha com no mínimo 8 caracteres, recebendo já os tokens de acesso e meu perfil criado com papel padrão `USER`.
3. Como **Usuário** cadastrado, quero fazer login com e-mail e senha (sem diferenciação de maiúsculas/minúsculas no e-mail) para receber um Access Token JWT e um Refresh Token.
4. Como **Usuário** com sessão ativa, quero renovar meu Access Token usando meu Refresh Token (com rotação automática invalidando o token anterior) e poder fazer logout revogando o token no servidor.
5. Como **Usuário** autenticado, quero consultar e atualizar meu nome e minhas **Preferências Nutricionais** padrão (`defaultWeeklyBudgetBrl`, `defaultGoal`, `defaultDailyProteinTargetGrams`, `defaultExcludedTags`) em `GET/PUT /api/v1/users/me`.
6. Como cliente HTTP da API, quero receber respostas padronizadas em RFC 7807 `ProblemDetail` para falhas de autenticação (`401`), acesso negado (`403`), conflito de e-mail já cadastrado (`409`) e erros de validação (`400`).

## Implementation Decisions

- **Persistência (`V6`):**
  - Tabela `users` com `id`, `name`, `email` único normalizado, `password_hash`, `role` (`USER`, `PROFESSIONAL`, `ADMIN`), `active`, preferências padrão (`default_weekly_budget_brl`, `default_goal`, `default_daily_protein_target_grams`, `default_excluded_tags`) e timestamps `created_at` / `updated_at`.
  - Tabela `refresh_tokens` com `id`, `user_id` (FK para `users`), `token_hash` único (SHA-256 em hex do token opaco), `expires_at`, `revoked` e `created_at`.
- **Segurança & Tokens (conforme ADR-0002):**
  - Spring Security stateless (`SessionCreationPolicy.STATELESS`), CSRF desabilitado para API Bearer, CORS unificado no filtro de segurança preservando `rendeprato.cors.allowed-origins`.
  - Access Token JWT assinado via HMAC-SHA256 (`NimbusJwtEncoder` / `NimbusJwtDecoder`, TTL padrão 15 minutos) transportado em `Authorization: Bearer <token>`.
  - Refresh Token opaco retornado no JSON (`AuthTokenResponse`), salvo em hash SHA-256 com TTL configurável (padrão 14 dias), rotacionado a cada `POST /api/v1/auth/refresh` e com revogação total dos tokens do usuário caso um token já revogado seja reutilizado.
  - `AuthenticationEntryPoint` e `AccessDeniedHandler` dedicados garantindo RFC 7807 `ProblemDetail` em `401` e `403`.
- **Rotas:**
  - Públicas: `POST /api/v1/auth/**` (`/register`, `/login`, `/refresh`, `/logout`), `POST /api/v1/planner/simulate`, `GET /api/v1/foods/**`, `GET /api/v1/taco/**`, `/swagger-ui.html`, `/swagger-ui/**`, `/v3/api-docs/**`, `/actuator/health`.
  - Autenticadas: `GET /api/v1/users/me`, `PUT /api/v1/users/me` e qualquer outra rota futura por padrão (`anyRequest().authenticated()`).
- **Reutilização de domínio:** normalização de `defaultExcludedTags` reutiliza `FoodItem.normalizeTags(...)`.

## Testing Decisions

- **Seam único acordado:** Testes de integração HTTP (`MockMvc`) com Spring Security Filter Chain real ativo sobre banco migrado pelo Flyway (`V1..V6`) em H2 modo PostgreSQL, verificando:
  - Acesso anônimo preservado em `/api/v1/planner/simulate`, `/api/v1/foods`, `/api/v1/taco` e `/actuator/health`.
  - Bloqueio `401` em formato `ProblemDetail` ao acessar `/api/v1/users/me` sem token ou com token inválido.
  - Cadastro (`201`), conflito por e-mail duplicado independente de maiúsculas (`409` `ProblemDetail`), validação de senha curta (`400`), login (`200`) e credenciais inválidas (`401` `ProblemDetail`).
  - Renovação via `/api/v1/auth/refresh` com rotação (token antigo rejeitado com `401` e revogação da sessão em caso de reuso) e logout (`/api/v1/auth/logout` retornando `204` e invalidando reuso).
  - Leitura e atualização de perfil e **Preferências Nutricionais** em `GET/PUT /api/v1/users/me`.

## Out of Scope

- Recuperação de senha via envio de e-mail / SMTP (ficará para entrega posterior com provedor transacional).
- Aplicação automática das preferências do usuário em endpoints autenticados do planejador ou preços regionais (`BACK-004` e `BACK-007`).
- Endpoints exclusivos de profissionais B2B (`BACK-016`).
