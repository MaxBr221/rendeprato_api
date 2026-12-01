# Spec — BACK-010: Suporte a múltiplas pessoas na casa (Família)

## Objetivo
Permitir simular uma **Cesta Semanal** para 1 pessoa, casal ou família (`householdSize` de `1` a `10` e/ou `householdProfiles`), somando metas proteicas, unindo **Restrições Alimentares**, consolidando **Unidades Comerciais** inteiras na lista de compras e respeitando o orçamento familiar total em `BigDecimal`.

## Regras de Negócio & Contrato
1. **Entrada (`PlanSimulationRequest`):**
   - `householdSize`: `Integer` opcional (`@Min(1)`, `@Max(10)`). Quando `null`, assume `1` (ou `householdProfiles.size()` se `householdProfiles` não estiver vazia).
   - `householdProfiles`: `List<HouseholdMemberProfileRequest>` opcional (`@Size(max = 10)`), onde cada item possui:
     - `label` (`String` opcional, até 60 chars)
     - `goal` (`GoalType` opcional; fallback para `request.goal()`)
     - `dailyProteinTargetGrams` (`Integer` opcional, `@Min(30) @Max(350)`; fallback para `goal.defaultDailyProteinGrams()`)
     - `excludedTags` (`List<String>` opcional)
   - Consistência: se tanto `householdSize` quanto `householdProfiles` forem informados e `householdSize != householdProfiles.size()`, lançar `BusinessRuleException` (`422 ProblemDetail`).
   - Construtores auxiliares de 5, 6 e 7 argumentos preservados para 100% de retrocompatibilidade.

2. **Resolução de Metas e Restrições (`ShoppingBasketOptimizerService`):**
   - **Tamanho efetivo (`effectiveHouseholdSize`):** `householdProfiles.size()` se presente; senão `householdSize != null ? householdSize : 1`.
   - **Meta diária de proteína familiar (`targetDailyProteinGrams`):**
     - Se `householdProfiles` estiver presente: soma das metas diárias de cada perfil (`p.dailyProteinTargetGrams() != null ? p.dailyProteinTargetGrams() : effectiveGoal.defaultDailyProteinGrams()`).
     - Caso contrário: `(request.dailyProteinTargetGrams() != null ? request.dailyProteinTargetGrams() : request.goal().defaultDailyProteinGrams()) * effectiveHouseholdSize`.
   - **Restrições unidas (`combinedExcludedTags`):** união normalizada de `request.excludedTags()` com `excludedTags` de todos os `householdProfiles`.

3. **Consolidação de Embalagens (`maxUnitsForItem`):**
   - Teto por alimento escalado por `effectiveHouseholdSize`: `(baseMaxUnits * effectiveHouseholdSize)`, permitindo consolidar embalagens inteiras para casal/família sem desperdício e sem estourar `weeklyBudgetBrl`.
   - Orçamento mínimo/máximo e verificação estrita em `BigDecimal`: `estimatedTotalBrl <= weeklyBudgetBrl` e `remainingBudgetBrl = weeklyBudgetBrl - estimatedTotalBrl`.

4. **Saída (`PlanSimulationResponse`):**
   - Mantém todos os campos existentes e adiciona:
     - `householdSize` (`Integer`)
     - `perPersonDailyProteinGrams` (`BigDecimal`, escala 1, `HALF_UP`: `estimatedDailyProteinGrams / householdSize`)
     - `perPersonWeeklyCostBrl` (`BigDecimal`, escala 2, `HALF_UP`: `estimatedTotalBrl / householdSize`)
   - Construtor auxiliar de 10 argumentos preservado se necessário, ou atualizado com uso consistente.

## Seams de Teste (TDD)
1. **Unitário (`ShoppingBasketOptimizerServiceTest`):**
   - Cenário **1 pessoa** (`householdSize` omitido -> `1`, métricas por pessoa = totais).
   - Cenário **casal (2 pessoas)** com `householdProfiles` distintos (metas somadas + união de `excludedTags` entre os perfis).
   - Cenário **família (4 pessoas)** via `householdSize = 4` (consolidação de embalagens inteiras respeitando `weeklyBudgetBrl`, `perPersonDailyProteinGrams` e `perPersonWeeklyCostBrl`).
   - Rejeição (`BusinessRuleException`) quando `householdSize` diverge de `householdProfiles.size()`.
2. **Integração HTTP (`PlannerIntegrationTest` ou `FamilyPlannerIntegrationTest`):**
   - `POST /api/v1/planner/simulate` para casal/família retornando `200 OK` com `householdSize`, `targetDailyProteinGrams`, `perPersonDailyProteinGrams` e `perPersonWeeklyCostBrl`, além de `422 ProblemDetail` quando `householdSize != householdProfiles.size()`.
