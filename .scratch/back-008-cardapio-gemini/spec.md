Status: ready-for-agent

# BACK-008: Cardápio & Roteiro de Marmitas com Gemini (`recipe`)

## Problem Statement

Depois de montar e salvar um **Plano Semanal** com a lista otimizada de compras e a **Despensa**, o **Usuário** ainda precisa descobrir como combinar aqueles ingredientes reais em marmitas práticas ou refeições ao longo dos 7 dias. Sem um guia culinário preso estritamente aos itens da sua cesta, a pessoa acaba desperdiçando ingredientes ou recorrendo a compras extras fora do orçamento.

## Solution

Introduzir o módulo `recipe` integrado ao SDK oficial `com.google.genai:google-genai` (modelo padrão `gemini-3.8-flash`) usando Structured Output JSON para gerar um **Roteiro Culinário** brasileiro realista a partir **estritamente** dos itens presentes no **Plano Semanal** (compras + **Despensa**), nos modos `MARMITAS_LOTE` (padrão) ou `CARDAPIO_7_DIAS`. O resultado é validado deterministicamente em Java para bloquear qualquer ingrediente fora do plano, não inclui preços nem calorias inventadas pela IA, é persistido como cache vinculado ao **Plano Semanal** (`V10`) e retorna falha graciosa `503 Service Unavailable` em `ProblemDetail` caso o serviço Gemini esteja indisponível ou não configurado.

## User Stories

1. Como **Usuário** autenticado com um **Plano Semanal** salvo, quero gerar um **Roteiro Culinário** no modo `MARMITAS_LOTE` (preparo em lote) ou `CARDAPIO_7_DIAS` (grade diária), para transformar minhas compras reais em refeições práticas da semana.
2. Como **Usuário** autenticado consultando novamente o mesmo plano e modo, quero receber o **Roteiro Culinário** já persistido em cache sem disparar nova chamada à API de IA, podendo enviar `forceRegenerate: true` apenas quando quiser uma nova variação.
3. Como **Usuário** preocupado com fidelidade ao orçamento, quero garantia determinística de que todo ingrediente listado no **Roteiro Culinário** referencia um `foodId` realmente presente no **Plano Semanal**, sem nenhum preço ou caloria inventada pela IA.
4. Como **Usuário** autenticado, quero isolamento estrito por dono do plano para que nenhum outro **Usuário** gere ou leia o **Roteiro Culinário** de um **Plano Semanal** meu (`404 ProblemDetail`).
5. Como cliente HTTP da API, quero receber resposta `503` padronizada em RFC 7807 `ProblemDetail` quando `GEMINI_API_KEY` não estiver configurada, houver falha/timeout no Gemini ou a resposta da IA violar o contrato de ingredientes do plano.

## Implementation Decisions

- **Persistência relacional (nova migration imutável `V10`):**
  - Tabela `weekly_plan_recipes` vinculada a `weekly_plans` (`plan_id` FK com `ON DELETE CASCADE`), contendo `mode` (`MARMITAS_LOTE` ou `CARDAPIO_7_DIAS`), `model_name`, `content_json` (`TEXT` com o JSON validado), `created_at` e `updated_at`, com constraint única `(plan_id, mode)`.
- **Contrato REST autenticado (`/api/v1/plans/{planId}/recipe`):**
  - `POST /api/v1/plans/{planId}/recipe` (`200 OK`): recebe `GenerateRecipeRequest` opcional (`mode`, padrão `MARMITAS_LOTE`; `forceRegenerate`, padrão `false`). Verifica propriedade do **Plano Semanal** (`404` se inexistente ou de outro usuário). Se já existir cache salvo para `(planId, mode)` e `!forceRegenerate`, retorna imediatamente o cache com `cached: true`; caso contrário, aciona o cliente Gemini, valida estritamente o JSON retornado, persiste/atualiza em `weekly_plan_recipes` e retorna `WeeklyRecipeResponse` com `cached: false`.
  - `GET /api/v1/plans/{planId}/recipe?mode=MARMITAS_LOTE` (`200 OK`): consulta o **Roteiro Culinário** salvo para o plano e modo informados (padrão `MARMITAS_LOTE`), retornando `404 ProblemDetail` se o plano não pertencer ao usuário ou se ainda não houver roteiro gerado para aquele modo.
- **Cliente Gemini & Validação Determinística:**
  - Interface de porta `RecipeGeneratorClient` implementada por `GoogleGenAiRecipeClient` usando `com.google.genai.Client` e `GenerateContentConfig` com `responseMimeType("application/json")` e `responseSchema(Schema)` (Structured Output JSON), além de timeout/tratamento de erro convertendo falhas de configuração, comunicação ou JSON inválido em `ServiceUnavailableException` (`503` `ProblemDetail`).
  - Prompt instrui o modelo a usar apenas a lista fechada de `{ foodId, name, category, availableGrams, unitLabel }` do plano e respeitar as `excludedTags`, proibindo adicionar ingredientes externos, preços em `R$` ou calorias estimadas.
  - Validação determinística pós-IA verifica se a estrutura possui título, ao menos uma etapa/refeição (`sections`), instruções práticas e que **todo** ingrediente em cada etapa possui um `foodId` pertencente ao conjunto permitido do plano — rejeitando respostas inválidas com `503` antes de persistir, e preenchendo o `foodName` canônico do catálogo Java.
  - `WeeklyRecipeResponse` inclui aviso educativo alinhado ao `PROJECT_CONTEXT.md` (não substitui acompanhamento de nutricionista).

## Testing Decisions

- **Seams acordados:**
  1. **Seam unitário (`WeeklyRecipeServiceTest`):** valida cache hit (`cached: true` sem chamar Gemini), `forceRegenerate: true`, validação determinística bloqueando ingrediente alucinado (`foodId` fora do plano -> `503`), isolamento anti-IDOR (`404`) e propagação de falha do provedor (`503`).
  2. **Seam HTTP de integração (`WeeklyRecipeIntegrationTest`):** usa `MockMvc` + Spring Security + Flyway `V1..V10` em H2 modo PostgreSQL com `RecipeGeneratorClient` stubado (`@MockitoBean`) verificando `401` anônimo, `POST /api/v1/plans/{planId}/recipe` nos modos `MARMITAS_LOTE` e `CARDAPIO_7_DIAS`, cache na segunda chamada (`cached: true`), `GET /api/v1/plans/{planId}/recipe` (`200` e `404` antes de gerar), isolamento entre Usuário A e Usuário B (`404`) e `503 ProblemDetail` quando Gemini falha ou alucina ingrediente.

## Out of Scope

- Compartilhamento público / exportação WhatsApp / PDF do cardápio (`BACK-011`).
- Rate limiting de chamadas Gemini por cota/IP (`BACK-012`).
- Substituição automática de ingredientes dentro de uma receita já salva.
