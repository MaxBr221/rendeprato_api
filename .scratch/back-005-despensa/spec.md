Status: ready-for-agent

# BACK-005: Despensa ("O que já tenho em casa") (`planner`)

## Problem Statement

Ao montar uma **Cesta Semanal**, muitas pessoas já possuem alimentos abertos ou estocados em casa (como meio pacote de arroz, feijão ou ovos). Hoje o planejador ignora completamente a **Despensa**, recomendando recomprar itens que já estão no armário e desperdiçando parte do orçamento semanal em Reais (`R$`) que poderia reforçar proteínas, frutas ou vegetais faltantes.

## Solution

Permitir informar os itens e quantidades em gramas disponíveis na **Despensa** tanto de forma pontual na simulação anônima quanto salva de forma persistente na conta do **Usuário** autenticado (`/api/v1/users/me/pantry`). O motor determinístico contabiliza as proteínas e calorias da **Despensa** na meta diária a custo `R$ 0,00`, abate essas quantidades do limite semanal de cada **Alimento Comprável** para evitar recompra excessiva, ignora itens que conflitem com alguma **Restrição Alimentar** ativa emitindo aviso educativo e retorna separadamente o que foi aproveitado de casa (`pantryItemsUsed`) do que precisa ser comprado no supermercado (`shoppingList`).

## User Stories

1. Como visitante sem login, quero informar pontualmente na requisição de simulação quais itens de **Alimento Comprável** e quantas gramas já tenho na **Despensa**, para que a lista de compras considere o que já tenho em casa sem exigir cadastro.
2. Como **Usuário** autenticado, quero consultar minha **Despensa** salva visualizando o identificador, nome, categoria, **Unidade Comercial**, peso de referência da embalagem e gramas disponíveis de cada **Alimento Comprável**, para acompanhar o que está registrado em casa.
3. Como **Usuário** autenticado, quero salvar ou atualizar em lote diversos itens da minha **Despensa** de forma idempotente em uma única requisição, para registrar rapidamente o que sobrou na cozinha antes de planejar a semana.
4. Como **Usuário** autenticado, quero remover um item específico da minha **Despensa** ou limpar toda a **Despensa** de uma só vez, para refletir o consumo dos alimentos ao longo das semanas.
5. Como **Usuário** autenticado, quero que a simulação da **Cesta Semanal** utilize automaticamente minha **Despensa** salva quando eu omitir `pantryItems` na requisição, economizando tempo a cada novo planejamento.
6. Como **Usuário** autenticado fazendo um teste rápido, quero poder enviar `pantryItems` explícito na requisição de simulação (inclusive lista vazia `[]`) tendo precedência sobre minha **Despensa** salva sem sobrescrever o que está persistido no banco.
7. Como pessoa planejando minhas compras, quero que os nutrientes (proteínas e calorias) dos itens da **Despensa** sejam somados na estimativa diária sem somar nenhum valor em `estimatedTotalBrl` nem duplicar na `shoppingList` itens cujo teto semanal já esteja suprido em casa.
8. Como pessoa com **Restrição Alimentar** ativa na simulação, quero que qualquer item da **Despensa** incompatível com minhas restrições seja desconsiderado com uma nota educativa clara, garantindo segurança alimentar na **Cesta Semanal**.
9. Como **Usuário** autenticado, quero isolamento estrito da minha **Despensa** para que nenhum outro **Usuário** visualize, modifique ou sofra interferência dos meus itens salvos.
10. Como cliente HTTP da API, quero receber erros padronizados em RFC 7807 `ProblemDetail` ao informar gramas inválidas (`400`), alimentos duplicados no mesmo lote ou simulação (`422`), **Alimento Comprável** inexistente ou inativo (`404`) ou acesso sem autenticação válida (`401`).

## Implementation Decisions

- **Persistência relacional (nova migration imutável `V8`):**
  - Nova tabela `user_pantry_items` relacionando **Usuário** (`user_id`, FK com cascata ao excluir conta) e **Alimento Comprável** (`food_id`, FK indexada com cascata), constraint única composta `(user_id, food_id)`, coluna `available_grams` inteira estritamente positiva (`CHECK (available_grams > 0)`) e timestamps `created_at` / `updated_at`.
- **Contrato HTTP autenticado da Despensa (`/api/v1/users/me/pantry`):**
  - `GET /api/v1/users/me/pantry`: retorna a lista ordenada por nome do **Alimento Comprável** contendo `foodId`, `foodName`, `category`, `unitLabel`, `unitGrams`, `availableGrams` e `updatedAt` dos itens ativos na **Despensa** do **Usuário**.
  - `PUT /api/v1/users/me/pantry`: recebe lote não vazio de itens (`foodId` positivo e `availableGrams` inteiro entre `1` e `50000`), rejeita `foodId` duplicado no mesmo lote (`422`), valida que todos os alimentos existem e estão ativos (`404`), executa upsert idempotente sob lock do **Usuário** (preservando demais itens já salvos fora do lote) e retorna a lista completa atualizada.
  - `DELETE /api/v1/users/me/pantry/{foodId}`: remove de forma idempotente o item da **Despensa** do **Usuário** e retorna `204 No Content`.
  - `DELETE /api/v1/users/me/pantry`: limpa toda a **Despensa** do **Usuário** e retorna `204 No Content`.
- **Contrato de simulação e precedência (`POST /api/v1/planner/simulate`):**
  - `PlanSimulationRequest` passa a aceitar o campo opcional `pantryItems` (`foodId` + `availableGrams` entre `1` e `50000`), mantendo total retrocompatibilidade quando omitido (`null`).
  - Precedência da **Despensa** na simulação: se `pantryItems` for informado na requisição (inclusive `[]`), prevalece exatamente o snapshot informado na requisição sem alterar o banco; se `pantryItems` for `null` e houver **Sessão Autenticada** válida, utilizam-se automaticamente os itens salvos em `user_pantry_items`; se anônimo com `pantryItems == null`, simula sem **Despensa**.
  - Em simulações autenticadas, a leitura do **Usuário**, dos valores de **Preço Personalizado** salvos, da **Despensa** salva e do catálogo ocorre em uma única transação somente leitura; chamadas anônimas não abrem consultas de usuário.
- **Regras determinísticas de cálculo em `BigDecimal`:**
  - Itens informados em `pantryItems` na requisição são validados quanto a unicidade de `foodId` (`422` se repetido) e existência/atividade no catálogo (`404` se inexistente ou inativo).
  - Itens da **Despensa** que possuam alguma tag listada em `excludedTags` são descartados da **Cesta Semanal** e geram nota educativa em `notes`.
  - Proteínas e calorias de cada item aproveitado da **Despensa** são calculadas de forma determinística em `BigDecimal` proporcionalmente a `availableGrams / 100` e somadas na estimativa semanal/diária (`estimatedDailyProteinGrams` e `estimatedDailyCalories`).
  - O custo financeiro da **Despensa** é sempre `R$ 0,00`: `estimatedTotalBrl` reflete apenas as compras em `shoppingList`, e `remainingBudgetBrl = weeklyBudgetBrl - estimatedTotalBrl`.
  - Abatimento de quantidade e teto semanal: quando a **Despensa** já contém ao menos uma **Unidade Comercial** inteira (`availableGrams >= unitGrams`) de um candidato essencial inicial, o motor não força a compra inicial daquele item; e na fase de reforço nutricional, a soma de gramas na **Despensa** mais gramas compradas nunca ultrapassa o teto semanal em gramas (`cap * unitGrams`) do alimento.
  - Caso a **Despensa** aproveitada já supra a semana e nenhuma compra adicional caiba ou seja necessária, `shoppingList` pode retornar vazia com `estimatedTotalBrl = 0.00` sem erro de orçamento insuficiente.
  - `PlanSimulationResponse` inclui `pantryItemsUsed` (ordenado por nome, contendo `foodId`, `name`, `category`, `availableGrams`, `totalProteinGrams` e `totalCalories`), retornando `[]` quando nenhum item da **Despensa** for utilizado.

## Testing Decisions

- Bons testes validam comportamento observável por meio de contratos públicos e exemplos independentes calculados na mão, nunca repetindo internamente a fórmula da implementação.
- **Seams acordados:**
  1. **Seam unitário no serviço otimizador (`planner`):** valida a matemática determinística em `BigDecimal` — custo `R$ 0,00` da **Despensa** em `estimatedTotalBrl`, soma exata de proteínas e calorias na média diária, bloqueio de recompra acima do teto semanal em gramas, caso em que a **Despensa** evita erro de cesta vazia e descarte de itens da **Despensa** incompatíveis com `excludedTags` com nota educativa.
  2. **Seam HTTP de integração (`MockMvc` + Spring Security + Flyway `V1..V8` em H2 modo PostgreSQL):** valida bloqueio `401` anônimo em `/api/v1/users/me/pantry`, upsert em lote, listagem ordenada, isolamento entre dois usuários, reset unitário/total (`204`), simulação anônima com `pantryItems`, aplicação automática da **Despensa** salva na simulação autenticada, precedência de `pantryItems` pontual (incluindo `[]`) sem alterar o banco e respostas `ProblemDetail` (`400`, `404`, `422`).

## Out of Scope

- Baixa automática de saldo da **Despensa** ao salvar ou concluir planos semanais (`BACK-007`).
- Reconhecimento de itens da **Despensa** por foto com IA multimodal.
- Controle de datas de validade de itens domésticos.
