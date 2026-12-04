
# Backlog Oficial do Backend — RendePrato (`rendeprato-api`)

> **Regra de execução:** este backlog deve ser executado **um item por vez**, somente quando solicitado via `/run BACK-XXX` (ex.: `/run BACK-001`). Nunca iniciar o próximo item automaticamente sem comando explícito.

---

## Base Já Entregue (`v0` — Ponto de Partida)

- [x] **Estrutura base Spring Boot 3.4.3 + Java 21 + PostgreSQL 16 (Docker Compose) + Flyway + Springdoc OpenAPI**
- [x] **Tabela inicial `foods` (`V1__create_foods_table.sql`) e carga inicial de 22 alimentos (`V2__seed_initial_foods.sql`)**
- [x] **`GET /api/v1/foods`** e **`GET /api/v1/foods/best-protein-value`** (`FoodController`)
- [x] **`POST /api/v1/planner/simulate`** com cálculo determinístico inicial em `BigDecimal` (`PlannerController` + `ShoppingBasketOptimizerService`)
- [x] **Tratamento padronizado RFC 7807 `ProblemDetail`** (`GlobalExceptionHandler`) e CORS liberado para `http://localhost:5173`
- [x] **Configuração base da Gemini API** (`pom.xml` com `com.google.genai:google-genai` e `GeminiProperties`)

> Referência de produto e arquitetura: [`docs/PROJECT_CONTEXT.md`](./PROJECT_CONTEXT.md)

---

## Resumo Geral

| ID | Título | Fase | Módulo | Depende de | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `BACK-001` | Carga completa da Tabela TACO (UNICAMP) | Fase 1 (MVP V1) | `food` | — | `CONCLUIDO` |
| `BACK-002` | Tags clínicas e nutricionais ampliadas | Fase 1 (MVP V1) | `food` / `planner` | `BACK-001` | `CONCLUIDO` |
| `BACK-003` | Autenticação e Cadastro de Usuários (JWT) | Fase 1 (MVP V1) | `auth` | — | `CONCLUIDO` |
| `BACK-004` | Preços regionais salvos por usuário | Fase 1 (MVP V1) | `food` | `BACK-003` | `CONCLUIDO` |
| `BACK-005` | Despensa ("O que já tenho em casa") | Fase 1 (MVP V1) | `planner` | `BACK-001` | `CONCLUIDO` |
| `BACK-006` | Troca Econômica em 1 Clique | Fase 1 (MVP V1) | `planner` | `BACK-001` | `CONCLUIDO` |
| `BACK-007` | Persistência de Cestas, Histórico e Modo Mercado | Fase 1 (MVP V1) | `plan` | `BACK-003`, `BACK-004` | `CONCLUIDO` |
| `BACK-008` | Cardápio & Roteiro de Marmitas com Gemini | Fase 1 (MVP V1) | `recipe` | `BACK-007` | `CONCLUIDO` |
| `BACK-009` | Leitor de Encarte de Supermercado com Gemini | Fase 2 (V1.1) | `flyer` | `BACK-001`, `BACK-003` | `CONCLUIDO` |
| `BACK-010` | Suporte a múltiplas pessoas na casa (Família) | Fase 2 (V1.1) | `planner` | `BACK-006` | `CONCLUIDO` |
| `BACK-011` | Compartilhamento & Exportação (Resumo / WhatsApp / PDF) | Fase 2 (V1.1) | `plan` | `BACK-007`, `BACK-008` | `CONCLUIDO` |
| `BACK-012` | Rate Limiting e Proteção de Endpoints Públicos/IA | Fase 2 (V1.1) | `common` / `config` | `BACK-003`, `BACK-008` | `CONCLUIDO` |
| `BACK-013` | Testes de Integração com PostgreSQL Real (Testcontainers) | Fase 2 (V1.1) | `test` | `BACK-007` | `CONCLUIDO` |
| `BACK-014` | Gestão de Planos e Cota Gratuita vs. Pro | Fase 3 (V2) | `billing` | `BACK-003`, `BACK-009` | `CONCLUIDO` |
| `BACK-015` | Gateway de Pagamento PIX + Cartão (Asaas / Mercado Pago) | Fase 3 (V2) | `billing` | `BACK-014` | `CONCLUIDO` |
| `BACK-016` | Módulo Profissional B2B (Nutricionistas / Personais) | Fase 3 (V2) | `b2b` | `BACK-003`, `BACK-011`, `BACK-015` | `PENDENTE` |
| `BACK-017` | LGPD, Auditoria e Observabilidade de Produção | Fase 3 (V2) | `common` / `ops` | `BACK-003` | `PENDENTE` |

---

## Fase 1 — Núcleo do Produto (MVP V1)

### `BACK-001` — Carga completa da Tabela TACO (UNICAMP)
- **Status:** `CONCLUIDO`
- **Concluído em:** 2026-11-27 — 597 registros oficiais em `taco_foods` (`GET /api/v1/taco`, paginado, com `q` e `category`); catálogo comprável expandido de 22 para 113 itens vinculados à TACO (`taco_code`) via migrations `V3`/`V4`; filtros `?q=` e `?limit=` em `/api/v1/foods`; ADR-0001, `GLOSSARY.md` e spec em `.scratch/back-001-tabela-taco/`. `mvn test`: 15/15 verdes.
- **Prioridade:** Alta
- **Módulo:** `food`
- **Depende de:** Nenhuma
- **Refinamento recomendado:** Médio (definir formato do dataset TACO, mapeamento de unidades comerciais em gramas e preservação dos 22 itens iniciais já referenciados)
- **Descrição:** Importar base real abrangente de alimentos brasileiros da Tabela TACO via migration/seed estruturado, com categorias (`FoodCategory`), setores de mercado (`MarketSection`), unidades comerciais realistas (`kg`, `dúzia`, `pacote 500g`, etc.) e preços médios de referência em `BigDecimal`.
- **Critérios de aceite:**
  - [x] Migration Flyway (ou importador idempotente validado em startup/migration) expande o catálogo com alimentos reais da Tabela TACO sem quebrar os IDs/nomes existentes na `V2`.
  - [x] `GET /api/v1/foods` e `GET /api/v1/foods/best-protein-value` suportam paginação/filtro ou resposta consistente sem degradação.
  - [x] Valores nutricionais por 100g, `unitGrams > 0` e `defaultPriceBrl > 0` validados por testes automatizados.

---

### `BACK-002` — Tags clínicas e nutricionais ampliadas
- **Status:** `CONCLUIDO`
- **Concluído em:** 2026-11-27 — Migration `V5__add_nutritional_restriction_tags.sql` aplicando `alto_sodio` (corte `>= 250 mg/100g` na TACO) e `alto_indice_glicemico` sobre o catálogo, suporte uniforme a `acucar_adicionado`, filtro `?excludedTags=` em `GET /api/v1/foods`, normalização compartilhada em `FoodItem`, alerta educativo de catálogo reduzido em `ShoppingBasketOptimizerService`, `GLOSSARY.md` atualizado e spec em `.scratch/back-002-tags-clinicas/`. `mvn test`: 21/21 verdes.
- **Prioridade:** Alta
- **Módulo:** `food` / `planner`
- **Depende de:** `BACK-001`
- **Refinamento recomendado:** Médio (alinhar limites de sódio/açúcar educativo conforme aviso regulatório CFN em `PROJECT_CONTEXT.md`)
- **Descrição:** Expandir `restriction_tags` e filtros no catálogo/planejador para contemplar também controle de **baixo sódio** (hipertensão) e **baixo açúcar** (diabetes), além de glúten, lactose, leite, carne, ovo, peixe e amendoim.
- **Critérios de aceite:**
  - [x] Catálogo e filtros aceitam restrições padronizadas (ex.: `alto_sodio`, `acucar_adicionado`, `lactose`, `gluten`, `carne`, `ovo`, `peixe`, `amendoim`) e/ou filtro por tags em `GET /api/v1/foods`.
  - [x] `POST /api/v1/planner/simulate` respeita as novas exclusões e retorna aviso educativo adequado quando restrições combinadas reduzem muito o pool.
  - [x] Testes unitários e de integração validam combinações de restrições clínicas e alimentares.

---

### `BACK-003` — Autenticação e Cadastro de Usuários (`auth`)
- **Status:** `CONCLUIDO`
- **Concluído em:** 2026-11-27
- **Prioridade:** Alta
- **Módulo:** `auth`
- **Depende de:** Nenhuma
- **Refinamento recomendado:** Alto (rodar `grill-with-docs` + `to-spec` para definir JWT/refresh, regras de senha, endpoints anônimos liberados e tabela `users`)
- **Descrição:** Adicionar Spring Security + JWT (access e refresh token), cadastro, login, endpoint de perfil autenticado e entidade `User` com preferências padrão (objetivo, restrições, orçamento semanal).
- **Critérios de aceite:**
  - [x] Endpoints públicos de simulação inicial (`POST /api/v1/planner/simulate`, `GET /api/v1/foods/**`, `/swagger-ui.html`, `/v3/api-docs`, `/actuator/health`) permanecem acessíveis sem login (experiência sem atrito na V1).
  - [x] Cadastro, login, refresh token e leitura/atualização de perfil do usuário (`GET/PUT /api/v1/users/me`) funcionando com senha criptografada (`BCrypt`) e JWT stateless.
  - [x] Testes de integração cobrindo sucesso, credenciais inválidas (401/403 padronizados em `ProblemDetail`) e acesso autenticado.

---

### `BACK-004` — Preços regionais salvos por usuário (`food`)
- **Status:** `CONCLUIDO`
- **Concluído em:** 2026-11-27 — Migration `V7__create_user_food_prices.sql`, endpoints autenticados em `/api/v1/users/me/food-prices` (`GET`, `PUT` em lote com lock por usuário, `DELETE /{foodId}` e `DELETE` total), aplicação automática em `POST /api/v1/planner/simulate` com precedência de `customPricesBrl` em `BigDecimal`, `GLOSSARY.md` atualizado e spec em `.scratch/back-004-precos-regionais/`. `mvn test`: 34/34 verdes.
- **Prioridade:** Média-Alta
- **Módulo:** `food`
- **Depende de:** `BACK-003`
- **Refinamento recomendado:** Baixo
- **Descrição:** Persistir tabela de preços personalizados por usuário (`user_food_prices`), permitindo salvar ajustes de preço feitos no supermercado e aplicá-los automaticamente nas próximas simulações.
- **Critérios de aceite:**
  - [x] Migration cria tabela `user_food_prices` vinculada a `users` e `foods`.
  - [x] Endpoints autenticados para listar, salvar/atualizar em lote e resetar preços customizados do usuário.
  - [x] Simulação do usuário autenticado considera automaticamente seus preços salvos (permitindo sobrescrita pontual via `customPricesBrl` no request).

---

### `BACK-005` — Despensa ("O que já tenho em casa")
- **Status:** `CONCLUIDO`
- **Concluído em:** 2026-11-28 — Migration `V8__create_user_pantry_items.sql`, endpoints autenticados em `/api/v1/users/me/pantry` (`GET`, `PUT` em lote com lock por usuário, `DELETE /{foodId}` e `DELETE` total), campo retrocompatível `pantryItems` em `PlanSimulationRequest` e `pantryItemsUsed` em `PlanSimulationResponse`, cálculo determinístico em `BigDecimal` (nutrientes somados na meta diária a custo `R$ 0,00`, abatimento de compra inicial e teto semanal em gramas, descarte de itens com `excludedTags` com nota educativa), `GLOSSARY.md` atualizado e spec em `.scratch/back-005-despensa/`. `mvn test`: 41/41 verdes.
- **Prioridade:** Média-Alta
- **Módulo:** `planner`
- **Depende de:** `BACK-001`
- **Refinamento recomendado:** Médio (decidir se entra via payload na simulação anônima + persistência para logado, e como calcula desconto nutricional/financeiro)
- **Descrição:** Suporte no `planner` (e persistência opcional para usuários autenticados) para informar itens e quantidades já existentes em casa, abatendo da lista de compras e mantendo o balanceamento nutricional dentro do orçamento em `BigDecimal`.
- **Critérios de aceite:**
  - [x] `PlanSimulationRequest` (ou extensão retrocompatível) aceita itens disponíveis na despensa (`foodId` + quantidade/gramas).
  - [x] Motor contabiliza macros/calorias dos itens da despensa na meta diária sem somar o custo deles no `estimatedTotalBrl` nem duplicar na lista de compras.
  - [x] Testes unitários e de integração garantem precisão financeira (`BigDecimal`) e nutricional.

---

### `BACK-006` — Troca Econômica em 1 Clique (`planner`)
- **Status:** `CONCLUIDO`
- **Concluído em:** 2026-11-29 — `POST /api/v1/planner/substitutions` e `POST /api/v1/planner/swap` (`BasketSwapService` + `PlannerController` + `SecurityConfig`), equivalência determinística em `BigDecimal` por categoria (`PROTEINA`/`LEGUMINOSA`/`GORDURA_BOA` por proteína, `CARBOIDRATO` por calorias, `VEGETAL`/`FRUTA` por peso), cálculo exato de deltas em `R$`/proteína/kcal, integração automática com preços e despensa salvos quando autenticado, `GLOSSARY.md` atualizado e spec em `.scratch/back-006-troca-economica/`. `mvn test`: 49/49 verdes.
- **Prioridade:** Alta
- **Módulo:** `planner`
- **Depende de:** `BACK-001`
- **Refinamento recomendado:** Médio (definir critério de equivalência por categoria/proteína e comportamento de bloqueio/substituição)
- **Descrição:** Endpoint dedicado para sugerir substitutos nutricionais mais baratos ou equivalentes para um item específico da cesta e recalcular toda a cesta mantendo orçamento e metas em `BigDecimal`.
- **Critérios de aceite:**
  - [x] Endpoint para listar alternativas compatíveis de um item da cesta (respeitando restrições `excludedTags` e mostrando impacto em `R$` e proteína).
  - [x] Endpoint para aplicar a troca recalculando totais da cesta e retornando a cesta atualizada sem estourar o `weeklyBudgetBrl`.
  - [x] Testes cobrindo troca bem-sucedida, restrições respeitadas e caso sem substituto mais barato.

---

### `BACK-007` — Persistência de Cestas, Histórico e Modo Mercado (`plan`)
- **Status:** `CONCLUIDO`
- **Concluído em:** 2026-11-30 — Migration `V9__create_weekly_plans_tables.sql` (`weekly_plans`, `plan_items`, `plan_pantry_items`), módulo `plan` com endpoints autenticados em `/api/v1/plans` (`POST`, `GET` histórico, `GET /{planId}`, `PATCH /{planId}/items/{itemId}` no Modo Mercado com `checkedItemsTotalBrl`, `overBudget` e sincronização opcional em `user_food_prices`, `PATCH /{planId}/status` para concluir/reabrir, `POST /{planId}/duplicate` e `DELETE /{planId}`), isolamento estrito anti-IDOR (`404`), `GLOSSARY.md` atualizado e spec em `.scratch/back-007-persistencia-modo-mercado/`. `mvn test`: 55/55 verdes.
- **Prioridade:** Alta
- **Módulo:** `plan`
- **Depende de:** `BACK-003`, `BACK-004`
- **Refinamento recomendado:** Médio (`to-spec` para modelar `weekly_plans`, `plan_items`, status de checklist e atualização de preço no mercado)
- **Descrição:** Salvar planos semanais (`weekly_plans` + `plan_items`), histórico de semanas do usuário, marcação de itens já colocados no carrinho no Modo Mercado e edição de preço ao vivo vinculada ao plano salvo.
- **Critérios de aceite:**
  - [x] Endpoints CRUD/fluxo para salvar uma simulação como plano semanal, listar histórico, abrir detalhes e duplicar/reabrir semana.
  - [x] Endpoints para marcar/desmarcar item comprado no carrinho e atualizar preço real de prateleira no plano salvo (recalculando totais com `BigDecimal`).
  - [x] Isolamento estrito por dono do plano (usuário A não acessa plano do usuário B).

---

### `BACK-008` — Cardápio & Roteiro de Marmitas com Gemini (`recipe`)
- **Status:** `CONCLUIDO`
- **Prioridade:** Alta
- **Módulo:** `recipe`
- **Depende de:** `BACK-007`
- **Refinamento recomendado:** Alto (rodar `grill-with-docs` + `to-spec` para definir formato 7 dias vs. marmitas em lote, prompt estruturado e fallback/cache de Gemini)
- **Descrição:** Integrar `com.google.genai:google-genai` (`gemini-3.8-flash`) para receber **estritamente** os itens e quantidades já calculados pelo Java e gerar cardápio brasileiro estruturado em JSON (refeições ou roteiro prático de marmitas), **sem jamais inventar preços ou calorias**.
- **Critérios de aceite:**
  - [x] Cliente/serviço Gemini usando SDK oficial `com.google.genai:google-genai` com Structured Output JSON e timeout/tratamento de falha gracioso (`ProblemDetail`).
  - [x] Validação determinística garantindo que o cardápio gerado referencia apenas alimentos presentes na cesta calculada.
  - [x] Cardápio gerado pode ser persistido junto ao `weekly_plan` para evitar reprocessamento repetido de IA.
  - [x] Testes automatizados com mock/stub da camada de IA validando contrato, fallback e persistência.
- **Concluído em:** Migration `V10__create_weekly_plan_recipes.sql` (`weekly_plan_recipes` com cache único por `(plan_id, mode)`), integração oficial `GoogleGenAiRecipeClient` com `com.google.genai:google-genai` Structured Output JSON (`Schema`), validação determinística contra compras + despensa (`ServiceUnavailableException` -> `503 ProblemDetail`), endpoints `POST /api/v1/plans/{planId}/recipe` e `GET /api/v1/plans/{planId}/recipe`, glossário atualizado (`Roteiro Culinário`) e suíte completa verde (`mvn test`: 61/61).

---

## Fase 2 — Diferencial Viral, Escala e Robustez (V1.1)

### `BACK-009` — Leitor de Encarte de Supermercado com Gemini (`flyer`)
- **Status:** `CONCLUIDO`
- **Prioridade:** Alta (diferencial competitivo)
- **Módulo:** `flyer`
- **Depende de:** `BACK-001`, `BACK-003`
- **Refinamento recomendado:** Alto (`grill-with-docs` + `to-spec` para limite de tamanho/tipo de imagem, schema `{ produto, preco, unidade }` e matching com TACO)
- **Descrição:** Endpoint para upload de foto de encarte/panfleto de supermercado; Gemini multimodal extrai `{ produto, preco, unidade }` em JSON estruturado, cruza com os alimentos do catálogo e gera preços promocionais aplicáveis na simulação da semana.
- **Critérios de aceite:**
  - [x] Upload multipart validado (tipo de imagem e tamanho máximo) + extração multimodal via `google-genai`.
  - [x] Retorno estruturado com itens extraídos, sugestão de vínculo (`foodId`) e nível de confiança para revisão do usuário antes de simular.
  - [x] Integração com `customPricesBrl` / prioridade de promoção no motor de otimização.
- **Concluído em:** Endpoint autenticado `POST /api/v1/flyer/extract` (`multipart/form-data`, JPEG/PNG/WebP até 5 MB com validação de MIME e magic bytes em `FlyerImageValidator` + handlers `413`/`400`/`422` `ProblemDetail` em `GlobalExceptionHandler`), cliente multimodal `GoogleGenAiFlyerClient` com `com.google.genai:google-genai` Structured Output JSON (`Schema`), matching determinístico `FlyerCatalogMatcher` (`HIGH`/`MEDIUM`/`LOW`/`NONE`), prioridade promocional via `promotionalFoodIds` em `PlanSimulationRequest` e `ShoppingBasketOptimizerService`, glossário (`Encarte Promocional`), spec em `.scratch/back-009-leitor-encarte/spec.md` e suíte completa verde (`mvn test`: 67/67).

---

### `BACK-010` — Suporte a múltiplas pessoas na casa (Família)
- **Status:** `CONCLUIDO`
- **Prioridade:** Média
- **Módulo:** `planner`
- **Depende de:** `BACK-006`
- **Refinamento recomendado:** Alto (`grill-with-docs` para decidir como somar metas, perfis e consolidação de embalagens)
- **Descrição:** Permitir simular uma cesta ajustada para N pessoas/perfis na mesma casa e lista de compras unificada, consolidando embalagens inteiras para reduzir sobras e desperdício.
- **Critérios de aceite:**
  - [x] Request aceita quantidade de pessoas / perfis com metas e restrições combinadas.
  - [x] Cálculo consolidado em `BigDecimal` mantendo custo dentro do orçamento familiar total.
  - [x] Testes validam cenários de 1 pessoa, casal e família.
- **Concluído em:** Suporte opcional a `householdSize` (1..10) e `householdProfiles` (`HouseholdMemberProfileRequest`) em `PlanSimulationRequest`, soma de metas diárias de proteína, união de `excludedTags` entre os moradores, consolidação escalada de embalagens inteiras e métricas por pessoa (`householdSize`, `perPersonDailyProteinGrams`, `perPersonWeeklyCostBrl`) em `PlanSimulationResponse`, glossário (`Perfil Familiar`), spec em `.scratch/back-010-familia/spec.md` e suíte completa verde (`mvn test`: 72/72).

---

### `BACK-011` — Compartilhamento & Exportação (Resumo / WhatsApp / PDF)
- **Status:** `CONCLUIDO`
- **Prioridade:** Média
- **Módulo:** `plan`
- **Depende de:** `BACK-007`, `BACK-008`
- **Refinamento recomendado:** Baixo
- **Descrição:** Gerar snapshot/link público resumido da cesta (*"Minha semana com Xg proteína/dia gastando R$ Y"*) e exportação formatada para WhatsApp/PDF, sempre incluindo o aviso educativo CFN.
- **Critérios de aceite:**
  - [x] Endpoint para gerar/consultar resumo compartilhável por token público (sem expor dados pessoais sensíveis do usuário).
  - [x] Endpoint/helper gerando resumo pronto para WhatsApp e/ou PDF da lista por setor + cardápio.
- **Concluído em:** Migration `V11__create_weekly_plan_shares.sql` (`weekly_plan_shares`), endpoints privados `POST/DELETE /api/v1/plans/{planId}/share`, `GET /api/v1/plans/{planId}/export/whatsapp` e `GET /api/v1/plans/{planId}/export/pdf` (`WeeklyPlanPdfGenerator` em Java puro), endpoint público `GET /api/v1/shared/{shareToken}` sem PII (`SharedPlanController` + `SecurityConfig`), glossário (`Resumo Compartilhável`), spec em `.scratch/back-011-compartilhamento/spec.md` e suíte completa verde (`mvn test`: 75/75).

---

### `BACK-012` — Rate Limiting e Proteção de Endpoints Públicos/IA
- **Status:** `CONCLUIDO`
- **Prioridade:** Alta antes de abrir tráfego público
- **Módulo:** `common` / `config`
- **Depende de:** `BACK-003`, `BACK-008`
- **Refinamento recomendado:** Médio
- **Descrição:** Proteger simulação anônima e endpoints que consomem Gemini API contra abuso e estouro de custo (limites por IP e por usuário autenticado).
- **Critérios de aceite:**
  - [x] Limite configurável por rota pública e rota de IA retornando HTTP `429` em formato `ProblemDetail`.
  - [x] Testes automatizados validam bloqueio após exceder cota e liberação normal dentro do limite.
- **Concluído em:** Propriedades `RateLimitProperties` (`rendeprato.rate-limit.*` em `application.yml`), motor thread-safe `RateLimitService` com `Clock` injetável e limite rígido `maxBuckets`, filtro `RateLimitingFilter` na `SecurityFilterChain` após `BearerTokenAuthenticationFilter` (rotas públicas por `remoteAddr` e rotas Gemini por `Jwt` subject) retornando HTTP `429 ProblemDetail` + `Retry-After` + `X-RateLimit-*`, spec em `.scratch/back-012-rate-limiting/spec.md` e suíte completa verde (`mvn test`: 78/78).

---

### `BACK-013` — Testes de Integração com PostgreSQL Real (Testcontainers)
- **Status:** `CONCLUIDO`
- **Prioridade:** Média
- **Módulo:** `test`
- **Depende de:** `BACK-007`
- **Refinamento recomendado:** Baixo
- **Descrição:** Complementar testes em H2 com suíte usando Testcontainers PostgreSQL garantindo fidelidade total das migrations Flyway, constraints e queries nativas.
- **Critérios de aceite:**
  - [x] Perfil/base de teste com Testcontainers rodando PostgreSQL 16 (mesma versão do `docker-compose.yml`).
  - [x] Fluxos críticos de migration + repositório + controller validados contra Postgres real.
- **Concluído em:** Dependências Testcontainers (`spring-boot-testcontainers`, `junit-jupiter`, `postgresql`) em `pom.xml`, perfil `postgres-test` (`application-postgres-test.yml` + `docker-java.properties`), base singleton `AbstractPostgresIntegrationTest` (`postgres:16-alpine`, `@ServiceConnection`, `@EnabledIf("isDockerAvailable")`), suíte `PostgresCriticalFlowsIntegrationTest` validando migrations `V1`–`V11`, cadastro/login/`409`, TACO/catálogo (`ESCAPE '\\'`), preço personalizado + despensa + simulação, plano semanal + Modo Mercado, cache `V10`, compartilhamento `V11` e anti-IDOR contra PostgreSQL 16.15 real, spec em `.scratch/back-013-testcontainers-postgres/spec.md` e suíte completa verde (`mvn test`: 79/79).

---

## Fase 3 — Monetização SaaS, B2B e Produção (V2)

### `BACK-014` — Gestão de Planos e Cota Gratuita vs. Pro (`billing`)
- **Status:** `CONCLUIDO`
- **Prioridade:** Média (V2)
- **Módulo:** `billing`
- **Depende de:** `BACK-003`, `BACK-009`
- **Refinamento recomendado:** Alto (`grill-with-docs` + `to-spec` para regras exatas de limite gratuito vs. Pro e período de carência)
- **Descrição:** Regras de controle de cota mensal no plano Gratuito (ex.: 1 geração completa grátis com card compartilhável) e liberação ilimitada (encarte semanal, despensa, histórico ilimitado) para assinantes Pro.
- **Critérios de aceite:**
  - [x] Entidade de assinatura/plano e contagem de uso mensal por usuário.
  - [x] Bloqueio claro com código de erro específico (`402`/`403` `ProblemDetail`) ao atingir cota do plano gratuito em recursos Pro.
- **Concluído em:** Migration `V12__create_billing_tables.sql` (`user_subscriptions` + `billing_monthly_usages` com `CHECK (>= 0)` e `UNIQUE (user_id, year_month)`), `BillingProperties` (`rendeprato.billing.*`), `UserSubscription` com carência `PAST_DUE`, expiração defensiva e renovação cumulativa, `BillingService` com `Clock` injetável, locks consistentes `users -> weekly_plans`, `BillingController` (`GET /api/v1/billing/subscription`, `POST /activate-pro` protegido por `ROLE_ADMIN`/`allowSelfServiceProActivation`, `POST /cancel`), `QuotaExceededException` (`402 ProblemDetail` `QUOTA_EXCEEDED`), aplicação de cotas em `plan/`, `recipe/` e `flyer/` (sem consumir cota em cache hit, `422` ou `503`), glossário (`Assinatura` e `Cota Mensal`), spec em `.scratch/back-014-gestao-planos-cota/spec.md` e suíte completa verde (`mvn test`: 82/82).

---

### `BACK-015` — Gateway de Pagamento PIX + Cartão (Asaas / Mercado Pago)
- **Status:** `CONCLUIDO`
- **Prioridade:** Média (V2)
- **Módulo:** `billing`
- **Depende de:** `BACK-014`
- **Refinamento recomendado:** Alto (`grill-with-docs` + `to-spec` para escolher Asaas vs. Mercado Pago, assinatura recorrente, idempotência e validação de assinatura de webhook)
- **Descrição:** Checkout de assinatura B2C (R$ 19,90/mês ou R$ 149/ano), webhooks idempotentes de confirmação/falha/cancelamento e atualização automática do plano do usuário.
- **Critérios de aceite:**
  - [x] Criação de cobrança/assinatura PIX e cartão desacoplada por interface de gateway.
  - [x] Endpoint de webhook validando assinatura/segredo do provedor e processando eventos de forma idempotente.
  - [x] Testes automatizados simulando aprovação, falha e cancelamento.
- **Concluído em:** `V13__create_payment_checkout_and_webhooks.sql`, `PaymentGatewayClient`, `AsaasPaymentGatewayClient`, `PaymentCheckoutService`, `PaymentWebhookService`, `PaymentCheckoutController`, `PaymentWebhookController`, `AsaasPaymentGatewayClientTest`, `PaymentCheckoutServiceTest`, `PaymentWebhookServiceTest`, `PaymentGatewayIntegrationTest` e `PostgresCriticalFlowsIntegrationTest` (`92/92` testes passando em H2 e PostgreSQL 16).

---

### `BACK-016` — Módulo Profissional B2B (Nutricionistas / Personais)
- **Status:** `PENDENTE`
- **Prioridade:** Média-Baixa (V2)
- **Módulo:** `b2b`
- **Depende de:** `BACK-003`, `BACK-011`, `BACK-015`
- **Refinamento recomendado:** Alto (`grill-with-docs` + `to-spec`)
- **Descrição:** Perfis profissionais, carteira de pacientes/clientes, geração de listas econômicas personalizadas dentro do orçamento do paciente e customização de marca/logo no link/PDF compartilhado.
- **Critérios de aceite:**
  - [ ] Papel `PROFESSIONAL` com gestão isolada dos próprios pacientes e planos atribuídos.
  - [ ] Suporte a nome comercial/logo no payload de compartilhamento/exportação.

---

### `BACK-017` — LGPD, Auditoria e Observabilidade de Produção
- **Status:** `PENDENTE`
- **Prioridade:** Alta antes de lançamento comercial
- **Módulo:** `common` / `ops`
- **Depende de:** `BACK-003`
- **Refinamento recomendado:** Médio
- **Descrição:** Logs estruturados sem vazamento de segredos/dados sensíveis, métricas de latência e custo de chamadas Gemini, endpoints LGPD de exportação/exclusão de conta e Dockerfile + CI/CD de produção.
- **Critérios de aceite:**
  - [ ] Endpoints de exportação e exclusão/anonimização de dados do usuário autenticado (LGPD).
  - [ ] Dockerfile multi-stage + workflow CI executando `mvn test` e build limpo.
  - [ ] Métricas Actuator e logs estruturados configurados sem expor `GEMINI_API_KEY` ou credenciais.
