Status: ready-for-agent

# BACK-007: Persistência de Cestas, Histórico e Modo Mercado (`plan`)

## Problem Statement

Até agora a **Cesta Semanal** existe apenas como resposta volátil de simulação: quando o **Usuário** fecha o aplicativo ou entra no corredor do supermercado sem conexão estável com a tela anterior, perde sua lista planejada, não consegue marcar o que já colocou no carrinho, não acompanha ao vivo quanto já gastou quando o preço da prateleira difere do estimado e não tem histórico para reaproveitar semanas anteriores.

## Solution

Introduzir o módulo de **Plano Semanal** (`plan`) autenticado para salvar uma **Cesta Semanal** (incluindo os itens aproveitados da **Despensa**), consultar o histórico de semanas, abrir detalhes completos, operar o **Modo Mercado** (marcando/desmarcando itens no carrinho e atualizando preços/quantidades reais de prateleira com recálculo imediato em `BigDecimal`, alerta de estouro de orçamento e sincronização opcional como **Preço Personalizado**), além de concluir, reabrir, duplicar ou excluir semanas com isolamento estrito por dono.

## User Stories

1. Como **Usuário** autenticado, quero salvar uma **Cesta Semanal** simulada como um **Plano Semanal** ativo (com título opcional, orçamento, objetivo, restrições, itens de compra e eventual **Despensa** aproveitada), para levá-la comigo ao supermercado.
2. Como **Usuário** autenticado, quero listar meu histórico de **Plano Semanal** ordenado do mais recente para o mais antigo, enxergando título, status, orçamento, total estimado, valor já marcado no carrinho e progresso de itens comprados.
3. Como **Usuário** autenticado, quero abrir os detalhes completos de um **Plano Semanal** com os itens organizados por **Setor de Mercado**, subtotais em `R$`, estimativas diárias de proteína e calorias, **Despensa** utilizada e alertas educativos.
4. Como **Usuário** no **Modo Mercado**, quero marcar e desmarcar cada item conforme coloco no carrinho físico, acompanhando separadamente o valor acumulado no carrinho (`checkedItemsTotalBrl`) e o total completo da lista (`estimatedTotalBrl`).
5. Como **Usuário** no **Modo Mercado**, quero editar o preço unitário real observado na gôndola (e opcionalmente a quantidade) de um item do plano, recalculando todos os totais em `BigDecimal`, sinalizando `overBudget: true` e saldo negativo quando a realidade da prateleira ultrapassar o orçamento planejado e salvando automaticamente esse valor como meu **Preço Personalizado** para as próximas semanas (a menos que eu desative a sincronização na requisição).
6. Como **Usuário** autenticado ao sair do caixa, quero marcar meu **Plano Semanal** como concluído (`COMPLETED`) — bloqueando edições acidentais no **Modo Mercado** — e poder reabri-lo (`ACTIVE`) caso precise complementar a compra.
7. Como **Usuário** autenticado planejando uma nova semana parecida com uma anterior, quero duplicar um **Plano Semanal** existente gerando uma nova semana ativa com todos os itens desmarcados no carrinho.
8. Como **Usuário** autenticado, quero poder excluir um **Plano Semanal** do meu histórico quando não precisar mais dele.
9. Como **Usuário** autenticado, quero isolamento absoluto dos meus planos para que nenhum outro **Usuário** consiga visualizar, alterar, duplicar ou excluir um **Plano Semanal** meu (recebendo `404` sem vazamento de existência).

## Implementation Decisions

- **Persistência relacional (nova migration imutável `V9`):**
  - Tabela `weekly_plans` vinculada ao **Usuário** (`user_id` com cascata ao remover conta), contendo `title`, `status` (`ACTIVE` ou `COMPLETED`), `goal`, `weekly_budget_brl` (`NUMERIC(10,2)` positivo), `target_daily_protein_grams`, `excluded_tags` e timestamps `created_at` / `updated_at`, indexada por `(user_id, created_at DESC, id DESC)`.
  - Tabela `plan_items` vinculada a `weekly_plans` (`ON DELETE CASCADE`) e a `foods`, com constraint única `(plan_id, food_id)`, índice em `food_id`, `quantity` inteira positiva, `unit_price_brl` (`NUMERIC(10,2)` positivo), `checked` booleano e timestamps.
  - Tabela `plan_pantry_items` vinculada a `weekly_plans` (`ON DELETE CASCADE`) e a `foods`, com constraint única `(plan_id, food_id)`, índice em `food_id` e `available_grams` positivo, preservando os nutrientes da **Despensa** aproveitada no plano salvo (inclusive para uso futuro na geração de cardápio em `BACK-008`).
- **Contrato REST autenticado (`/api/v1/plans`):**
  - `POST /api/v1/plans` (`201 Created`): cria um **Plano Semanal** `ACTIVE`. Se `title` for omitido ou em branco, assume título padrão. Se `unitPriceBrl` de um item for omitido, resolve pelo **Preço Personalizado** salvo do **Usuário** ou pelo **Preço de Referência** do alimento ativo. Valida alimentos ativos e sem duplicidade (`404` / `422`).
  - `GET /api/v1/plans` (`200 OK`): retorna o histórico resumido do **Usuário** ordenado do mais recente ao mais antigo, carregando itens em lote sem N+1 queries.
  - `GET /api/v1/plans/{planId}` (`200 OK`): retorna detalhes completos do plano do **Usuário** (`404` se inexistente ou pertencente a outro **Usuário**).
  - `PATCH /api/v1/plans/{planId}/items/{itemId}` (`200 OK`): atualiza `checked`, `unitPriceBrl` e/ou `quantity` de um item pertencente ao plano `ACTIVE` (`422` se todos os campos forem nulos ou se o plano estiver `COMPLETED`). Quando `unitPriceBrl` é informado e `saveAsCustomPrice` não for `false` (padrão `true`), sincroniza o valor na tabela de **Preço Personalizado** do **Usuário**.
  - `PATCH /api/v1/plans/{planId}/status` (`200 OK`): altera o status entre `ACTIVE` e `COMPLETED` (concluir ou reabrir semana).
  - `POST /api/v1/plans/{planId}/duplicate` (`201 Created`): clona o plano do **Usuário** em um novo registro `ACTIVE` com todos os itens `checked = false` e título opcional no corpo da requisição.
  - `DELETE /api/v1/plans/{planId}` (`204 No Content`): remove o plano do **Usuário** (`404` se inexistente ou de outro dono).
- **Regras financeiras e nutricionais em `BigDecimal`:**
  - `estimatedTotalBrl` soma `unitPriceBrl * quantity` de todos os itens do plano; `checkedItemsTotalBrl` soma apenas os itens com `checked = true`; `remainingBudgetBrl = weeklyBudgetBrl - estimatedTotalBrl` (podendo ficar negativo no **Modo Mercado** quando a gôndola subir de preço); `overBudget` indica `estimatedTotalBrl > weeklyBudgetBrl` e adiciona alerta claro em `notes`.
  - `estimatedDailyProteinGrams` e `estimatedDailyCalories` somam os itens de compra e os itens da **Despensa** vinculados ao plano divididos por `7` dias (`HALF_UP`), mantendo custo `R$ 0,00` para a **Despensa**.

## Testing Decisions

- Bons testes validam comportamento observável nos contratos públicos com exemplos independentes calculados à mão, sem acoplamento a detalhes internos.
- **Seams acordados:**
  1. **Seam unitário no serviço de planos (`plan`):** valida criação com resolução de preços e macros da **Despensa**, cálculo exato em `BigDecimal` de `estimatedTotalBrl`, `checkedItemsTotalBrl`, `remainingBudgetBrl` e `overBudget` no **Modo Mercado**, sincronização opcional com **Preço Personalizado**, bloqueio de edição em plano `COMPLETED`, reabertura (`ACTIVE`), duplicação com reset de `checked` e isolamento anti-IDOR (`404`).
  2. **Seam HTTP de integração (`MockMvc` + Spring Security + Flyway `V1..V9` em H2 modo PostgreSQL):** valida bloqueio `401` anônimo, fluxo ponta a ponta (`POST /api/v1/plans` -> `GET /api/v1/plans` -> `GET /{planId}` -> `PATCH /{planId}/items/{itemId}` marcando carrinho e atualizando preço real com reflexo em `/api/v1/users/me/food-prices` -> `PATCH /{planId}/status` concluindo e reabrindo -> `POST /{planId}/duplicate` -> `DELETE /{planId}`), isolamento estrito entre **Usuário** A e **Usuário** B (`404` em `GET`, `PATCH`, `POST /duplicate` e `DELETE`) e erros `ProblemDetail` (`400`, `404`, `422`).

## Out of Scope

- Geração e persistência de receitas/cardápio com Gemini vinculadas ao **Plano Semanal** (`BACK-008`).
- Compartilhamento público por link/WhatsApp/PDF (`BACK-011`).
- Baixa automática de gramas na **Despensa** do **Usuário** ao concluir um plano.
