# Spec — BACK-013: Testes de Integração com PostgreSQL Real (Testcontainers)

## Objetivo
Complementar os testes existentes em H2 com uma suíte de integração rodando contra **PostgreSQL 16 real** (`postgres:16-alpine`, mesma imagem do `docker-compose.yml`), validando integralmente as migrations Flyway (`V1` a `V11`), constraints únicas/chaves estrangeiras, queries JPQL/nativas e fluxos críticos ponta a ponta.

## Decisões de Arquitetura
1. **Dependências (`pom.xml`, escopo `test`):**
   - `org.springframework.boot:spring-boot-testcontainers`
   - `org.testcontainers:junit-jupiter`
   - `org.testcontainers:postgresql`
2. **Perfil Dedicado (`src/test/resources/application-postgres-test.yml`):**
   - `spring.jpa.hibernate.ddl-auto: validate`
   - `spring.flyway.enabled: true`
   - `rendeprato.rate-limit.enabled: false`
   - `rendeprato.security.jwt.*` de teste.
3. **Classe Base (`AbstractPostgresIntegrationTest`):**
   - Container singleton `PostgreSQLContainer<>("postgres:16-alpine")` com `@ServiceConnection` do Spring Boot 3.4 e `@Testcontainers(disabledWithoutDocker = true)` para não quebrar builds em ambientes sem Docker daemon, executando contra Postgres 16 real sempre que Docker estiver disponível.
4. **Suíte Crítica (`PostgresCriticalFlowsIntegrationTest`):**
   - Valida aplicação das migrations `V1`–`V11` no PostgreSQL 16 real (`flyway_schema_history`).
   - Valida fluxo completo: cadastro/login (`409` em e-mail duplicado), consulta TACO (`ESCAPE '\\'`), simulação com preço/despensa, persistência de `WeeklyPlan` + `Modo Mercado`, geração/cache de `WeeklyPlanRecipe` (`V10`, `@MockitoBean RecipeGeneratorClient`), compartilhamento público (`V11`, `GET /api/v1/shared/{shareToken}` e `DELETE /share`) e isolamento anti-IDOR.
