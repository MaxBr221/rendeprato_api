# RendePrato API (`rendeprato-api`)

Backend oficial do **RendePrato** — otimizador de compras saudáveis e cardápios pelo orçamento real em Reais (R$).

> Todo o histórico de concepção, posicionamento de mercado, análise competitiva, marca e decisões arquiteturais está documentado em [`docs/PROJECT_CONTEXT.md`](docs/PROJECT_CONTEXT.md).

## Stack

- **Java 21 LTS** + **Spring Boot 3.4** + **Spring Security (JWT)** + **Maven**
- **PostgreSQL 16** + **Flyway** (migrations e carga inicial de alimentos)
- **Springdoc OpenAPI / Swagger UI** (contrato compartilhado com o futuro repositório `rendeprato-web`)
- **Google Gemini API** (`com.google.genai:google-genai`, modelo padrão configurado `gemini-3.8-flash`)

## Estrutura Inicial dos Módulos

- `auth/`: cadastro, login, refresh token com rotação (`ADR-0002`), logout e perfil/preferências do usuário (`/api/v1/users/me`).
- `config/`: segurança stateless JWT HS256, Rate Limiting por IP/usuário (`RateLimitingFilter`, `429 ProblemDetail`), CORS unificado (preparado para Vite em `http://localhost:5173`), OpenAPI (`bearerAuth`) e propriedades da Gemini API.
- `food/`: catálogo de alimentos brasileiros (macros por 100g, unidade de compra, preço de referência em R$, tags de restrição, proteína por Real) e tabela de preços personalizados por usuário (`/api/v1/users/me/food-prices`).
- `planner/`: motor determinístico em `BigDecimal` que monta a cesta otimizada (suportando múltiplos moradores/perfis familiares via `householdSize` / `householdProfiles` e prioridade promocional), desconta itens da despensa (`/api/v1/users/me/pantry` ou `pantryItems`) e executa a Troca Econômica em 1 clique (`/api/v1/planner/substitutions` e `/api/v1/planner/swap`).
- `plan/`: persistência de planos semanais (`/api/v1/plans`), histórico, duplicação/conclusão e Modo Mercado (checklist de carrinho e edição de preço/quantidade na gôndola).
- `recipe/`: geração e cache persistido de Roteiro Culinário (`MARMITAS_LOTE` / `CARDAPIO_7_DIAS`) via Gemini Structured Output JSON (`/api/v1/plans/{planId}/recipe`).
- `flyer/`: leitor multimodal de encartes de supermercado via Gemini (`/api/v1/flyer/extract`) com validação de imagem (JPEG/PNG/WebP até 5 MB) e matching determinístico ao catálogo.
- `billing/`: gestão de Assinatura (`FREE` vs. `PRO`, período de carência `PAST_DUE`) e controle de Cota Mensal por usuário (`/api/v1/billing/subscription`, bloqueio `402 ProblemDetail`).
- `common/`: tratamento padronizado de erros HTTP com `ProblemDetail` (RFC 7807).

## Como Rodar Localmente

### 1. Pré-requisitos
- Java 21
- Maven 3.9+
- Docker (para o PostgreSQL local)

### 2. Subir o PostgreSQL
```bash
cp .env.example .env
docker compose up -d
```

### 3. Executar a API
Em desenvolvimento local, utilize o perfil `dev` (ou defina `JWT_SECRET` com pelo menos 32 bytes):
```bash
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

### 4. Acessar Documentação e Endpoints
- **Swagger UI:** `http://localhost:8080/swagger-ui.html`
- **OpenAPI JSON:** `http://localhost:8080/v3/api-docs`
- **Healthcheck:** `http://localhost:8080/actuator/health`
- **Cadastro e sessão (públicos):** `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `POST /api/v1/auth/refresh`, `POST /api/v1/auth/logout`
- **Perfil do usuário (JWT Bearer):** `GET /api/v1/users/me`, `PUT /api/v1/users/me`
- **Preços personalizados do usuário (JWT Bearer):** `GET /api/v1/users/me/food-prices`, `PUT /api/v1/users/me/food-prices`, `DELETE /api/v1/users/me/food-prices/{foodId}`, `DELETE /api/v1/users/me/food-prices`
- **Despensa do usuário (JWT Bearer):** `GET /api/v1/users/me/pantry`, `PUT /api/v1/users/me/pantry`, `DELETE /api/v1/users/me/pantry/{foodId}`, `DELETE /api/v1/users/me/pantry`
- **Planos Semanais e Modo Mercado (JWT Bearer):** `POST /api/v1/plans`, `GET /api/v1/plans`, `GET /api/v1/plans/{planId}`, `PATCH /api/v1/plans/{planId}/items/{itemId}`, `PATCH /api/v1/plans/{planId}/status`, `POST /api/v1/plans/{planId}/duplicate`, `DELETE /api/v1/plans/{planId}`
- **Planos semanais e Modo Mercado (JWT Bearer):** `POST /api/v1/plans`, `GET /api/v1/plans`, `GET /api/v1/plans/{planId}`, `PATCH /api/v1/plans/{planId}/items/{itemId}`, `PATCH /api/v1/plans/{planId}/status`, `POST /api/v1/plans/{planId}/duplicate`, `DELETE /api/v1/plans/{planId}`
- **Compartilhamento e Exportação:** `POST /api/v1/plans/{planId}/share`, `DELETE /api/v1/plans/{planId}/share`, `GET /api/v1/plans/{planId}/export/whatsapp`, `GET /api/v1/plans/{planId}/export/pdf` e consulta pública `GET /api/v1/shared/{shareToken}`
- **Assinatura e Cotas (JWT Bearer):** `GET /api/v1/billing/subscription`, `POST /api/v1/billing/subscription/activate-pro`, `POST /api/v1/billing/subscription/cancel`
- **Checkout e Webhooks de Pagamento (Asaas PIX/Cartão):** `POST /api/v1/billing/checkout` (JWT Bearer) e `POST /api/v1/billing/webhooks/asaas` (header `asaas-access-token`, idempotente)
- **Roteiro Culinário com Gemini (JWT Bearer):** `POST /api/v1/plans/{planId}/recipe`, `GET /api/v1/plans/{planId}/recipe`
- **Leitor de Encarte com Gemini (JWT Bearer):** `POST /api/v1/flyer/extract` (`multipart/form-data`, campo `file`)
- **Catálogo de alimentos compráveis:** `GET /api/v1/foods` (filtros opcionais `?category=`, `?q=` e `?excludedTags=`)
- **Melhor custo-benefício proteico:** `GET /api/v1/foods/best-protein-value` (filtro opcional `?limit=`)
- **Referência oficial Tabela TACO (597 itens):** `GET /api/v1/taco` (paginado: `?page=0&size=20&q=&category=`)
- **Simular cesta otimizada:** `POST /api/v1/planner/simulate`
- **Sugerir alternativas de Troca Econômica:** `POST /api/v1/planner/substitutions`
- **Aplicar Troca Econômica em 1 clique:** `POST /api/v1/planner/swap`

Exemplo de payload para `POST /api/v1/planner/simulate`:
```json
{
  "weeklyBudgetBrl": 130.00,
  "goal": "HIPERTROFIA",
  "dailyProteinTargetGrams": 120,
  "excludedTags": ["lactose"]
}
```

## Testes
```bash
mvn test
```

A suíte inclui testes unitários, integração em H2 e testes contra **PostgreSQL 16 real** via Testcontainers (`PostgresCriticalFlowsIntegrationTest`, perfil `postgres-test`, executados automaticamente quando o Docker estiver disponível).
