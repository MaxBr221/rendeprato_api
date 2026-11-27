# RendePrato API (`rendeprato-api`)

Backend oficial do **RendePrato** — otimizador de compras saudáveis e cardápios pelo orçamento real em Reais (R$).

> Todo o histórico de concepção, posicionamento de mercado, análise competitiva, marca e decisões arquiteturais está documentado em [`docs/PROJECT_CONTEXT.md`](docs/PROJECT_CONTEXT.md).

## Stack

- **Java 21 LTS** + **Spring Boot 3.4** + **Maven**
- **PostgreSQL 16** + **Flyway** (migrations e carga inicial de alimentos)
- **Springdoc OpenAPI / Swagger UI** (contrato compartilhado com o futuro repositório `rendeprato-web`)
- **Google Gemini API** (`com.google.genai:google-genai`, modelo padrão configurado `gemini-3.8-flash`)

## Estrutura Inicial dos Módulos

- `config/`: configurações de CORS (preparado para Vite em `http://localhost:5173`), OpenAPI e propriedades da Gemini API.
- `food/`: catálogo de alimentos brasileiros (macros por 100g, unidade de compra, preço de referência em R$, tags de restrição e cálculo de proteína por Real).
- `planner/`: motor determinístico em `BigDecimal` que monta a cesta otimizada e a lista de compras dentro do orçamento semanal informado.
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
```bash
mvn spring-boot:run
```

### 4. Acessar Documentação e Endpoints
- **Swagger UI:** `http://localhost:8080/swagger-ui.html`
- **OpenAPI JSON:** `http://localhost:8080/v3/api-docs`
- **Healthcheck:** `http://localhost:8080/actuator/health`
- **Catálogo de alimentos:** `GET /api/v1/foods`
- **Melhor custo-benefício proteico:** `GET /api/v1/foods/best-protein-value`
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
