# Spec — BACK-014: Gestão de Planos e Cota Gratuita vs. Pro (`billing`)

## Objetivo
Implementar o módulo `billing` para controle de **Assinatura** (`FREE` vs. `PRO`), **Cota Mensal** por usuário autenticado (`RECIPE_GENERATION`, `FLYER_EXTRACTION`, `SAVED_PLAN`), período de carência (`PAST_DUE` com `gracePeriodEndsAt`) e bloqueio HTTP `402 Payment Required` em `ProblemDetail` ao exceder limites do plano gratuito.

## Decisões de Arquitetura
1. **Migrations (`V12__create_billing_tables.sql`):**
   - `user_subscriptions`: `id`, `user_id` UNIQUE FK (`ON DELETE CASCADE`), `tier` (`FREE`/`PRO`), `status` (`ACTIVE`/`PAST_DUE`/`CANCELED`), `current_period_start`, `current_period_end`, `grace_period_ends_at`, `created_at`, `updated_at`.
   - `billing_monthly_usages`: `id`, `user_id` FK (`ON DELETE CASCADE`), `year_month` (`VARCHAR(7)`, ex. `"2026-12"`), `recipes_generated` (`INT`), `flyer_extractions` (`INT`), `plans_saved` (`INT`), `updated_at`, com `UNIQUE (user_id, year_month)` para contagem atômica e idempotente por mês/ano UTC.
2. **Regras de Domínio & Carência (`BillingProperties` + `BillingService`):**
   - Propriedades configuráveis em `application.yml` (`rendeprato.billing`):
     - `freeRecipesPerMonth` (padrão `2`)
     - `freeFlyerExtractionsPerMonth` (padrão `2`)
     - `freeSavedPlansPerMonth` (padrão `5`)
     - `proGracePeriodDays` (padrão `3`)
     - `allowSelfServiceProActivation` (padrão `false` em produção; exige `ROLE_ADMIN` ou gateway `BACK-015` quando `false`)
   - Usuários sem registro explícito em `user_subscriptions` possuem perfil efetivo `FREE / ACTIVE`.
   - **Efetividade Pro:** usuário tem acesso `PRO` ilimitado quando `tier == PRO` e:
     - `status == ACTIVE` e (`currentPeriodEnd == null || !now.isAfter(currentPeriodEnd)`), ou
     - `status == PAST_DUE` e `gracePeriodEndsAt != null && !now.isAfter(gracePeriodEndsAt)`.
   - Quando `PAST_DUE` ultrapassa `gracePeriodEndsAt` ou `status == CANCELED`, o nível efetivo cai para `FREE` (aplicando cotas mensais).
   - **Cache hits (`GET/POST recipe` em cache) e falhas (`503 Gemini`, `422 imagem inválida`) NÃO consomem cota.** O consumo só é gravado após sucesso da operação.
3. **Bloqueio `402 Payment Required` (`QuotaExceededException` + `GlobalExceptionHandler`):**
   - Ao atingir ou exceder a cota no plano efetivo `FREE`, lança `QuotaExceededException` mapeada para HTTP `402 Payment Required` em formato RFC 7807 `ProblemDetail`:
     - `title`: `"Cota do plano gratuito excedida"`
     - Propriedades extras: `code = "QUOTA_EXCEEDED"`, `resource` (`RECIPE_GENERATION` / `FLYER_EXTRACTION` / `SAVED_PLAN`), `used`, `limit`, `effectiveTier = "FREE"`.
4. **Endpoints REST (`/api/v1/billing/subscription`, JWT obrigatório):**
   - `GET /api/v1/billing/subscription`: retorna assinatura, `effectiveTier`, `inGracePeriod`, `gracePeriodEndsAt`, e consumo/limites do mês atual.
   - `POST /api/v1/billing/subscription/activate-pro`: ativa plano `PRO` para o usuário autenticado (contrato preparatório para o checkout/webhook do `BACK-015`).
   - `POST /api/v1/billing/subscription/cancel`: cancela assinatura `PRO` retornando ao plano `FREE`.
   - Service expõe `markPastDue(userId)` para transição para `PAST_DUE` com carência configurada (usado por webhook `BACK-015` e testes).

## Seams de Teste (TDD)
1. **Unitário (`BillingServiceTest`):**
   - Usuário `FREE` respeita cotas (`recipes`, `flyer`, `saved_plans`), bloqueia na chamada `N+1` com `QuotaExceededException` (`QUOTA_EXCEEDED`), vira o mês UTC via `Clock` e libera novamente.
   - Usuário `PRO ACTIVE` e `PRO PAST_DUE` dentro da carência têm acesso ilimitado; após expirar `gracePeriodEndsAt` via `Clock`, passa a respeitar cotas `FREE` e bloqueia ao exceder.
2. **Integração HTTP (`BillingIntegrationTest`):**
   - `401` anônimo em `/api/v1/billing/**`.
   - Consulta `GET /api/v1/billing/subscription` para usuário novo (`FREE`, uso zero).
   - Esgotamento da cota gratuita em `POST /api/v1/flyer/extract` / `POST /api/v1/plans/{planId}/recipe` / `POST /api/v1/plans` retornando `402 ProblemDetail` com `code = "QUOTA_EXCEEDED"`, garantindo que erro `503` ou cache hit não consome cota.
   - `POST /api/v1/billing/subscription/activate-pro` libera acesso ilimitado (`200 OK`) e `POST /cancel` retorna para `FREE`.
