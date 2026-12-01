# Spec — BACK-009: Leitor de Encarte de Supermercado com Gemini (`flyer`)

## Objetivo
Permitir que um **Usuário** autenticado envie uma foto de **Encarte Promocional** de supermercado (`JPEG`, `PNG` ou `WebP`, até 5 MB), extrair itens `{ produto, preco, unidade }` via Gemini multimodal com Structured Output JSON, realizar o vínculo determinístico com o catálogo ativo de **Alimento Comprável** (`foodId` + nível de confiança), e permitir aplicar esses preços promocionais (`customPricesBrl` + `promotionalFoodIds`) na simulação da **Cesta Semanal**.

## Decisões de Arquitetura
1. **Stateless (`POST /api/v1/flyer/extract`):**
   - Não persiste imagens nem cria tabela no banco; retorna JSON estruturado para revisão do usuário antes de simular.
   - Autenticação obrigatória via JWT Bearer (`BACK-003`).
2. **Validação de Upload Multipart:**
   - Tipos aceitos: `image/jpeg`, `image/png`, `image/webp`.
   - Limite de tamanho: `5 MB` (`5 * 1024 * 1024` bytes), com `spring.servlet.multipart.max-file-size: 5MB` e `max-request-size: 6MB`.
   - Validação explícita em Java: arquivo não vazio, tamanho `<= 5 MB`, `Content-Type` permitido e verificação dos *magic bytes* reais (`FF D8 FF` para JPEG, `89 50 4E 47` para PNG, `RIFF....WEBP` para WebP), retornando `422 ProblemDetail` (`BusinessRuleException`), além de `413` / `400 ProblemDetail` para erros multipart de servlet (`MaxUploadSizeExceededException`, `MissingServletRequestPartException`, `MultipartException`).
3. **Extração Multimodal com Gemini (`GoogleGenAiFlyerClient`):**
   - Interface `FlyerExtractorClient` para testabilidade sem rede.
   - `GoogleGenAiFlyerClient` usa `com.google.genai.Client` com `Content.fromParts(Part.fromText(prompt), Part.fromBytes(imageBytes, mimeType))` e `GenerateContentConfig` (`responseMimeType("application/json")`, `responseSchema(FLYER_SCHEMA)`).
   - Envia resumo enxuto do catálogo ativo (ou deixa Gemini sugerir `suggestedFoodId` opcional) e proíbe inventar itens ilegíveis.
   - Se `GEMINI_API_KEY` não estiver configurada ou houver falha da API/parse, loga e lança `ServiceUnavailableException` (`503 ProblemDetail`).
4. **Matching Determinístico e Confiança (`FlyerCatalogMatcher` / `FlyerService`):**
   - Para cada item extraído (`productName`, `priceBrl > 0`, `unitLabel`):
     - Valida se `suggestedFoodId` sugerido pelo Gemini existe entre os alimentos ativos do catálogo e possui compatibilidade textual mínima.
     - Executa matching determinístico normalizado (remoção de acentos, lowercase, tokenização e Jaccard/contenção contra `FoodItem.name`).
     - Classifica confiança em `FlyerMatchConfidence`: `HIGH`, `MEDIUM`, `LOW`, `NONE` (quando `NONE`, `foodId = null`).
   - Retorna lista de `FlyerExtractedItemResponse` + `suggestedCustomPricesBrl: Map<Long, BigDecimal>` + `suggestedPromotionalFoodIds: List<Long>` (contendo os itens com `foodId != null` e preço válido, prontos para o usuário revisar e enviar ao `POST /api/v1/planner/simulate`).
5. **Prioridade de Promoção no Otimizador (`ShoppingBasketOptimizerService`):**
   - `PlanSimulationRequest` ganha campo opcional `List<Long> promotionalFoodIds` (retrocompatível via construtores auxiliares).
   - Itens presentes em `promotionalFoodIds` recebem bônus de prioridade na seleção/ordenação do otimizador (respeitando `excludedTags`, orçamento semanal `weeklyBudgetBrl` e metas nutricionais).

## Seams de Teste (TDD)
1. **Unitário (`FlyerServiceTest` + `ShoppingBasketOptimizerServiceTest`):**
   - Validação de upload (vazio, > 5MB, MIME inválido, magic bytes adulterados).
   - Matching determinístico (`HIGH`, `MEDIUM`, `LOW`, `NONE`), validação contra `foodId` inexistente sugerido pela IA, `suggestedCustomPricesBrl` e `suggestedPromotionalFoodIds`.
   - Prioridade de `promotionalFoodIds` no `ShoppingBasketOptimizerService` (item promocional priorizado dentro do orçamento sem furar `excludedTags`).
2. **Integração HTTP (`FlyerIntegrationTest` com `@MockitoBean FlyerExtractorClient`):**
   - `401 ProblemDetail` sem JWT.
   - `422 ProblemDetail` para arquivo inválido (ex.: `.txt` ou magic bytes inválidos).
   - `503 ProblemDetail` quando `FlyerExtractorClient` lança `ServiceUnavailableException`.
   - `200 OK` com upload JPEG/PNG válido retornando itens extraídos, vínculo `foodId`, confiança, `suggestedCustomPricesBrl` e `suggestedPromotionalFoodIds`.
   - Integração ponta a ponta passando `customPricesBrl` + `promotionalFoodIds` para `POST /api/v1/planner/simulate`.
