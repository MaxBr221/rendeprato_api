Status: ready-for-agent

# BACK-006: Troca Econômica em 1 Clique (`planner`)

## Problem Statement

Mesmo quando a **Cesta Semanal** inicial cabe no orçamento, a pessoa pode não gostar de um corte ou ingrediente sugerido, ou encontrar no corredor do supermercado um item fora de promoção e querer trocá-lo rapidamente por uma opção mais barata da mesma função nutricional sem refazer todo o planejamento nem perder o controle do gasto em Reais (`R$`).

## Solution

Disponibilizar dois endpoints públicos (com suporte automático a **Preço Personalizado** e **Despensa** salvos quando houver **Sessão Autenticada**) para consultar alternativas compatíveis de **Troca Econômica** para um item da cesta — exibindo quantidade equivalente e impacto exato em `R$`, proteína e calorias — e aplicar a troca em 1 clique, substituindo apenas o item alvo, preservando os demais itens da cesta e recalculando todos os totais financeiros e nutricionais de forma 100% determinística em `BigDecimal` sem jamais estourar o orçamento semanal.

## User Stories

1. Como visitante sem login ou **Usuário** autenticado, quero consultar alternativas compatíveis para um **Alimento Comprável** da minha **Cesta Semanal**, para descobrir opções de menor ou igual custo na mesma categoria antes de decidir trocar.
2. Como pessoa avaliando uma **Troca Econômica**, quero visualizar para cada alternativa a quantidade sugerida, o **Setor de Mercado**, o preço unitário e total em `R$`, a flag `cheaper` e a diferença (`delta`) em Reais, gramas de proteína e calorias em relação ao item atual, para entender o impacto financeiro e nutricional em 1 olhar.
3. Como pessoa com **Restrição Alimentar**, quero que todas as alternativas sugeridas respeitem estritamente minhas tags excluídas (`excludedTags`), nunca sugerindo alimentos incompatíveis.
4. Como pessoa consultando alternativas para um item que já é o mais barato compatível na sua categoria, quero receber uma lista vazia acompanhada de uma mensagem clara informando que não há substituto de menor ou igual custo disponível.
5. Como visitante ou **Usuário** autenticado, quero aplicar a **Troca Econômica** em 1 clique informando a cesta atual, o alimento de origem e o alimento substituto, recebendo a **Cesta Semanal** atualizada com os demais itens preservados e a economia refletida diretamente em `estimatedTotalBrl` e `remainingBudgetBrl`.
6. Como **Usuário** autenticado, quero que tanto a sugestão de alternativas quanto a aplicação da **Troca Econômica** considerem automaticamente meus valores salvos de **Preço Personalizado** e minha **Despensa** salva (respeitando sobrescritas pontuais enviadas na requisição).
7. Como pessoa tentando aplicar uma troca inválida, quero receber bloqueio claro em RFC 7807 `ProblemDetail` caso o substituto ultrapasse o orçamento semanal (`422`), viole alguma **Restrição Alimentar** (`422`), pertença a outra categoria (`422`), exceda o teto semanal somado à **Despensa** (`422`), o item de origem não esteja na cesta (`422`) ou o alimento não exista/esteja inativo (`404`).

## Implementation Decisions

- **Rotas e segurança:**
  - `POST /api/v1/planner/substitutions` e `POST /api/v1/planner/swap` liberados publicamente sem exigir login (mantendo a experiência sem atrito da V1), mas resolvendo automaticamente **Preço Personalizado** e **Despensa** salvos em uma única transação somente leitura quando houver Bearer JWT válido.
- **Critério determinístico de equivalência e sugestão (`/api/v1/planner/substitutions`):**
  - Candidatos elegíveis devem estar ativos, pertencer à mesma categoria (`FoodCategory`) do alimento alvo, ser distintos do próprio alimento alvo e de eventuais `excludeFoodIds` informados, não possuir nenhuma tag em `excludedTags` e possuir folga no teto semanal em gramas considerando a **Despensa**.
  - A quantidade equivalente ideal (`>= 1`, limitada à folga de unidades até o teto semanal) é calculada em `BigDecimal` com arredondamento `HALF_UP`: pela proteína total do item atual nas categorias proteicas (`PROTEINA`, `LEGUMINOSA`, `GORDURA_BOA`), pelas calorias totais em `CARBOIDRATO` e pelo peso total em gramas em `VEGETAL` e `FRUTA`.
  - Caso o custo da quantidade equivalente ideal exceda o gasto atual no item de origem (`currentTotalPriceBrl`), a quantidade sugerida é reduzida até a maior quantidade inteira `>= 1` cujo subtotal seja menor ou igual a `currentTotalPriceBrl`. Se mesmo `1` unidade custar mais que `currentTotalPriceBrl`, o candidato é descartado da listagem de **Troca Econômica**.
  - Ordenação determinística: opções estritamente mais baratas (`priceDeltaBrl < 0`) precedem opções de mesmo custo (`priceDeltaBrl == 0`), desempatadas pelo melhor custo-benefício nutricional da categoria (**Proteína por Real** nas proteicas, calorias por Real em carboidratos e menor subtotal em hortifrúti) e nome em ordem alfabética, aceitando parâmetro opcional `limit` quando o cliente desejar limitar a quantidade retornada.
  - Quando nenhum candidato atender aos critérios, retorna `alternatives: []` e mensagem explicativa clara.
- **Aplicação previsível da troca (`/api/v1/planner/swap`):**
  - Recebe parâmetros da simulação (`weeklyBudgetBrl`, `goal`, `dailyProteinTargetGrams`, `excludedTags`, `customPricesBrl`, `pantryItems`), a `currentBasket` (`foodId` + `quantity`), `fromFoodId`, `toFoodId` e `targetQuantity` opcional.
  - Valida unicidade e existência ativa dos itens da cesta e do substituto (`404` se inexistente/inativo; `422` se `currentBasket` tiver IDs duplicados, se algum item da cesta violar `excludedTags` ou estourar o teto semanal, se `fromFoodId` não estiver na cesta, se `fromFoodId == toFoodId`, se `toFood` violar `excludedTags` ou se `toFood` pertencer a categoria diferente de `fromFood`).
  - Remove `fromFoodId` da cesta e adiciona/mescla `toFoodId`: se `targetQuantity` for informada, valida que cabe na folga do teto semanal (considerando eventual quantidade já existente de `toFoodId` na cesta + **Despensa**) e no orçamento semanal restante; se `targetQuantity` for omitida, calcula a quantidade equivalente limitada à folga do teto semanal e ao orçamento semanal disponível. Se nem `1` unidade couber no teto ou no `weeklyBudgetBrl`, rejeita com `422`.
  - Mantém inalterados todos os demais itens da `currentBasket` e recalcula de forma determinística em `BigDecimal` `estimatedTotalBrl`, `remainingBudgetBrl`, `estimatedDailyProteinGrams`, `estimatedDailyCalories`, `pantryItemsUsed` e `notes`, retornando `PlanSimulationResponse`.

## Testing Decisions

- Bons testes exercitam contratos públicos com exemplos numéricos independentes calculados à mão, sem acoplamento a métodos privados.
- **Seams acordados:**
  1. **Seam unitário no serviço de troca (`planner`):** valida cálculo de quantidade equivalente, deltas exatos em `BigDecimal` (`priceDeltaBrl`, `proteinDeltaGrams`, `calorieDelta`), respeito a `excludedTags` e teto da **Despensa**, retorno vazio com mensagem no caso sem substituto mais barato, preservação dos demais itens e economia real em `remainingBudgetBrl` ao aplicar a troca, e bloqueios `422`/`404` (estouro de orçamento, categoria incompatível, restrição alimentar, item ausente na cesta).
  2. **Seam HTTP de integração (`MockMvc` + Spring Security + Flyway em H2 modo PostgreSQL):** valida acesso público sem login em `POST /api/v1/planner/substitutions` e `POST /api/v1/planner/swap`, integração de ponta a ponta simulando cesta -> listando substitutos -> aplicando troca em 1 clique, uso automático de **Preço Personalizado** e **Despensa** salvos quando autenticado e erros RFC 7807 `ProblemDetail` (`400`, `404`, `422`).

## Out of Scope

- Persistência direta da troca em um plano semanal salvo no banco (`BACK-007`).
- Troca simultânea de múltiplos itens na mesma requisição.
- Sugestão de substituições culinárias dentro de receitas geradas por IA (`BACK-008`).
