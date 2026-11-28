Status: ready-for-agent

# BACK-004: Preços Regionais Salvos por Usuário (`food`)

## Problem Statement

Os preços de supermercado variam significativamente entre regiões e bairros do Brasil. Hoje, mesmo após criar uma conta e manter uma **Sessão Autenticada**, o **Usuário** precisa reenviar manualmente seus ajustes de **Preço Personalizado** a cada nova simulação de **Cesta Semanal**, pois a plataforma não persiste os valores reais de prateleira observados por ele.

## Solution

Permitir que o **Usuário** autenticado salve, consulte, atualize em lote e resete seus valores de **Preço Personalizado** por **Alimento Comprável**, aplicando-os automaticamente sempre que ele simular uma **Cesta Semanal** autenticado — preservando a possibilidade de sobrescrita pontual no payload da simulação e mantendo intactas a simulação anônima e a listagem pública do catálogo com **Preço de Referência**.

## User Stories

1. Como **Usuário** autenticado, quero consultar todos os meus registros de **Preço Personalizado** salvos, visualizando o identificador, nome, **Unidade Comercial**, **Preço de Referência** e meu **Preço Personalizado** de cada **Alimento Comprável**, para conferir e revisar minha tabela regional.
2. Como **Usuário** autenticado no supermercado, quero salvar ou atualizar vários valores de **Preço Personalizado** em uma única requisição em lote de forma idempotente, para registrar rapidamente os preços reais da gôndola.
3. Como **Usuário** autenticado, quero remover o **Preço Personalizado** de um único **Alimento Comprável** ou resetar toda a minha tabela personalizada de uma vez, para voltar a utilizar o **Preço de Referência** quando desejar.
4. Como **Usuário** autenticado, quero que a simulação da **Cesta Semanal** utilize automaticamente meus valores salvos de **Preço Personalizado** sem que eu precise reenviá-los em toda requisição, para ter orçamentos fiéis à minha região.
5. Como **Usuário** autenticado testando uma promoção específica do dia, quero que um **Preço Personalizado** enviado pontualmente na requisição de simulação tenha precedência sobre meu valor salvo e sobre o **Preço de Referência**, sem sobrescrever minha tabela persistida.
6. Como visitante sem login, quero continuar simulando uma **Cesta Semanal** e consultando o catálogo de **Alimento Comprável** normalmente sem atrito, utilizando **Preço de Referência** e eventuais preços pontuais informados na própria simulação.
7. Como **Usuário** autenticado, quero isolamento estrito dos meus preços salvos para que nenhum outro **Usuário** visualize, altere ou sofra interferência dos meus valores de **Preço Personalizado**.
8. Como cliente HTTP da API, quero receber erros padronizados em RFC 7807 `ProblemDetail` ao enviar preços menores ou iguais a zero (`400`), alimentos repetidos no mesmo lote (`422`), **Alimento Comprável** inexistente ou inativo (`404`) ou requisições sem autenticação válida (`401`).

## Implementation Decisions

- **Persistência relacional (nova migration imutável `V7`):**
  - Nova tabela `user_food_prices` relacionando **Usuário** (`user_id`, FK com cascata ao excluir conta) e **Alimento Comprável** (`food_id`, FK para catálogo), com restrição única composta `(user_id, food_id)`, coluna `price_brl` em `NUMERIC(10, 2)` estritamente positiva e timestamps `created_at` / `updated_at`.
  - Índice em `user_id` (coberto pela constraint única `(user_id, food_id)`) para leitura rápida na listagem e na simulação.
- **Contrato HTTP autenticado (`/api/v1/users/me/food-prices`):**
  - `GET /api/v1/users/me/food-prices`: retorna a lista ordenada por nome do **Alimento Comprável** contendo `foodId`, `foodName`, `unitLabel`, `defaultPriceBrl`, `customPriceBrl` e `updatedAt` apenas dos itens com **Preço Personalizado** salvo pelo **Usuário**.
  - `PUT /api/v1/users/me/food-prices`: recebe lote não vazio de itens (`foodId` e `priceBrl` em `BigDecimal` com escala de centavos, `0.01` a `5000.00`), rejeita `foodId` duplicado no mesmo lote (`422`), valida que todos os alimentos referenciados existem e estão ativos (`404` caso contrário), executa upsert idempotente dos itens informados (preservando demais preços já salvos que não vieram no lote) e retorna a lista atualizada do **Usuário**.
  - `DELETE /api/v1/users/me/food-prices/{foodId}`: remove de forma idempotente o **Preço Personalizado** daquele alimento para o **Usuário** autenticado e retorna `204 No Content`.
  - `DELETE /api/v1/users/me/food-prices`: remove todos os registros de **Preço Personalizado** do **Usuário** autenticado e retorna `204 No Content`.
- **Precedência determinística na simulação (`POST /api/v1/planner/simulate`):**
  - Rota permanece pública para visitantes sem token; quando a requisição traz um Bearer JWT válido, os preços salvos do **Usuário** são carregados como mapa base e sobrescritos chave a chave por qualquer entrada presente em `customPricesBrl` da própria requisição.
  - Ordem final de resolução de preço por **Alimento Comprável**: `customPricesBrl` da requisição > **Preço Personalizado** salvo do **Usuário** > **Preço de Referência** do catálogo.
  - Toda aritmética financeira permanece 100% determinística em `BigDecimal`.
- **Fronteira do catálogo público:**
  - `GET /api/v1/foods` e `GET /api/v1/foods/best-protein-value` permanecem inalterados exibindo o **Preço de Referência** público.

## Testing Decisions

- Bons testes verificam comportamento observável através da interface pública, sem acoplamento a métodos privados ou estrutura interna.
- **Seam único acordado:** Testes de integração HTTP (`MockMvc`) com cadeia real do Spring Security e banco H2 em modo PostgreSQL migrado via Flyway (`V1..V7`), seguindo o padrão já estabelecido nos testes de integração de autenticação e catálogo:
  - Bloqueio `401` (`ProblemDetail`) para acesso anônimo aos endpoints de `/api/v1/users/me/food-prices`.
  - Fluxo completo de upsert em lote (`PUT`), atualização de preço existente, listagem ordenada (`GET`), isolamento entre dois usuários distintos e reset unitário e total (`DELETE` retornando `204`).
  - Validações de erro em `ProblemDetail` para preço inválido (`400`), alimento duplicado no lote (`422`) e alimento inexistente (`404`).
  - Simulação de **Cesta Semanal** (`POST /api/v1/planner/simulate`) comprovando: aplicação automática do **Preço Personalizado** salvo quando autenticado, precedência de `customPricesBrl` pontual sobre o preço salvo sem alterar o valor persistido, e ausência de impacto sobre simulações anônimas ou de outros usuários.

## Out of Scope

- Exibição de preços personalizados diretamente nas rotas públicas de listagem do catálogo (`GET /api/v1/foods/**`).
- Edição de preço vinculada a um plano semanal específico no Modo Mercado (`BACK-007`).
- Extração automática de preços promocionais a partir de foto de encarte com IA (`BACK-009`).
- Histórico temporal de variação de preços por supermercado.
