Status: ready-for-agent

# BACK-002: Tags clínicas e nutricionais ampliadas

## Problem Statement

O catálogo de **Alimento Comprável** e o simulador de **Cesta Semanal** já suportam restrições clássicas (`lactose`, `gluten`, `carne`, `ovo`, `peixe`, `amendoim`, `leite`), mas ainda não oferecem filtros para quem busca **controle de sódio** ou **controle de açúcares e carboidratos de alto índice glicêmico**. Além disso, `GET /api/v1/foods` ainda não aceita exclusão por tags na listagem do catálogo e o planejador não emite um alerta educativo específico quando restrições combinadas reduzem drasticamente o conjunto de alimentos elegíveis.

## Solution

Expandir o conjunto padronizado de **Restrição Alimentar** com as tags nutricionais educativas `alto_sodio`, `alto_indice_glicemico` e `acucar_adicionado`, aplicar a classificação via nova migration Flyway sobre os 113 alimentos existentes com base nos dados reais de sódio e carboidratos/fibras da **Referência TACO**, expor o filtro opcional `?excludedTags=` em `GET /api/v1/foods` mantendo retrocompatibilidade total e emitir um aviso educativo em `notes` de `POST /api/v1/planner/simulate` quando a combinação de filtros estreitar demais o catálogo disponível.

## User Stories

1. Como pessoa buscando controle de sódio, quero informar `"alto_sodio"` em `excludedTags` ao simular minha **Cesta Semanal**, para excluir conservas, pães industrializados, queijos salgados, leite em pó e amendoim salgado (`>= 250 mg` de sódio por 100g na TACO) mantendo carnes frescas, ovos, frutas, vegetais e grãos crus.
2. Como pessoa buscando controle glicêmico / baixo açúcar, quero informar `"alto_indice_glicemico"` e/ou `"acucar_adicionado"` em `excludedTags`, para priorizar carboidratos integrais/fibrosos (`Arroz integral cru`, `Aveia em flocos`, `Batata-doce`, `Feijões`, `Lentilha`, `Grão-de-bico`) e evitar amidos, féculas, farinhas refinadas, arroz branco, macarrão comum e batata inglesa.
3. Como usuário consultando o catálogo de **Alimento Comprável** em `GET /api/v1/foods`, quero filtrar opcionalmente por `?excludedTags=` (ex.: `?excludedTags=lactose,alto_sodio`), combinável com `?category=` e `?q=`, para visualizar apenas os alimentos compatíveis com meu perfil.
4. Como usuário combinando múltiplas restrições clínicas e alimentares (ex.: sem carne + sem lactose + sem glúten + controle de sódio + controle glicêmico), quero receber um aviso educativo claro em `notes` quando o catálogo elegível ficar muito restrito (ou uma mensagem `422` clara se zero itens restarem), reforçando o caráter educativo da ferramenta sem substituir acompanhamento profissional.

## Implementation Decisions

- **Tags nutricionais adicionadas via migration `V5`:**
  - `alto_sodio`: aplicado a todo **Alimento Comprável** cuja **Referência TACO** vinculada tenha `sodium_mg_per_100g >= 250.00` (`Sardinha em lata drenada`, `Pão de forma de aveia`, `Queijo muçarela fatiado`, `Pão de forma integral`, `Leite em pó desnatado`, `Amendoim torrado sem casca`, `Ervilha em conserva drenada`, `Atum ralado em conserva`, `Queijo ricota fresca`).
  - `alto_indice_glicemico`: aplicado aos itens refinados/de rápida absorção e baixa fibra do catálogo atual (`Amido de milho`, `Goma de tapioca (fécula)`, `Farinha de arroz`, `Farinha de mandioca crua`, `Arroz branco tipo 1 cru`, `Arroz branco tipo 2 cru`, `Macarrão comum`, `Batata inglesa`), preservando integrais, tubérculos fibrosos (`Batata-doce`, `Mandioca`, `Inhame`, `Cará`), leguminosas e frutas in natura.
  - `acucar_adicionado`: suportada de forma uniforme nos filtros e no otimizador para alimentos adoçados presentes ou futuros do catálogo.
- **Filtro em `GET /api/v1/foods`:** adicionar parâmetro opcional `excludedTags` (aceitando valores separados por vírgula ou repetidos), compartilhando a normalização de tags (`trim` + lowercase) com o planejador para evitar duplicação de lógica, e preservando retorno em lista direta (`List<FoodResponse>`).
- **Aviso educativo no planejador (`ShoppingBasketOptimizerService`):**
  - Manter o aviso regulatório educativo padrão em `notes`.
  - Quando `!excludedTags.isEmpty()` e o pool elegível ficar severamente reduzido (menos de 15 alimentos elegíveis, ou menos de 4 categorias distintas, ou menos de 3 fontes de proteína elegíveis), adicionar uma nota educativa específica informando quantos alimentos e categorias restaram após os filtros combinados e recomendando revisar as restrições ou buscar orientação de nutricionista.
  - Quando restar zero alimento elegível, manter HTTP `422` via `BusinessRuleException`.

## Testing Decisions

- **Seams acordados:**
  1. Testes unitários em `ShoppingBasketOptimizerService` (lógica pura de filtragem combinada, metas em `BigDecimal`, aviso educativo de catálogo reduzido e erro quando zero itens restam).
  2. Testes de integração HTTP (`MockMvc` + Flyway até `V5` + JPA em H2 modo PostgreSQL) validando `GET /api/v1/foods?excludedTags=...` e `POST /api/v1/planner/simulate` com restrições clínicas (`alto_sodio`, `alto_indice_glicemico`, `acucar_adicionado`) combinadas com restrições alimentares (`lactose`, `gluten`, `carne`).

## Out of Scope

- Exposição de endpoint de metadados/UI das tags ou alterações no repositório frontend `rendeprato-web`.
- Prescrição clínica individualizada ou cálculo de carga glicêmica por refeição (escopo futuro de receitas/nutrição B2B).
