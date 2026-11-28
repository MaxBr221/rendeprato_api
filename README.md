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
- `config/`: segurança stateless JWT HS256, CORS unificado (preparado para Vite em `http://localhost:5173`), OpenAPI (`bearerAuth`) e propriedades da Gemini API.
- `food/`: catálogo de alimentos brasileiros (macros por 100g, unidade de compra, preço de referência em R$, tags de restrição, proteína por Real) e tabela de preços personalizados por usuário (`/api/v1/users/me/food-prices`).
- `planner/`: motor determinístico em `BigDecimal` que monta a cesta otimizada e a lista de compras dentro do orçamento semanal informado, descontando itens da despensa (`/api/v1/users/me/pantry` ou `pantryItems`).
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
- **Catálogo de alimentos compráveis:** `GET /api/v1/foods` (filtros opcionais `?category=`, `?q=` e `?excludedTags=`)
- **Melhor custo-benefício proteico:** `GET /api/v1/foods/best-protein-value` (filtro opcional `?limit=`)
- **Referência oficial Tabela TACO (597 itens):** `GET /api/v1/taco` (paginado: `?page=0&size=20&q=&category=`)
- **Simular cesta otimizada:** `POST /api/v1/planner/simulate`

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
