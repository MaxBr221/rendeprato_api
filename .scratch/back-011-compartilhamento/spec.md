# Spec — BACK-011: Compartilhamento & Exportação (Resumo / WhatsApp / PDF)

## Objetivo
Permitir que o **Usuário** gere um link público resumido e seguro do seu **Plano Semanal** (*"Minha semana com Xg proteína/dia gastando R$ Y"*) sem expor dados pessoais sensíveis, além de exportar a lista de compras agrupada por **Setor de Mercado** e o eventual **Roteiro Culinário** em formato **WhatsApp** e **PDF**, sempre com o aviso educativo CFN.

## Decisões de Arquitetura
1. **Migration `V11__create_weekly_plan_shares.sql`:**
   - Tabela `weekly_plan_shares` (`id`, `plan_id` UNIQUE FK `ON DELETE CASCADE`, `share_token` UNIQUE `VARCHAR(64)`, `created_at`).
   - Um link compartilhável ativo por plano (idempotente ao gerar novamente, revogável via `DELETE /api/v1/plans/{planId}/share`).
2. **Endpoints Autenticados (`plan/` + anti-IDOR `findByIdAndUserId`):**
   - `POST /api/v1/plans/{planId}/share`: cria/retorna `ShareLinkResponse` (`shareToken`, `headline`, `notes`, `createdAt`).
   - `DELETE /api/v1/plans/{planId}/share`: remove o link compartilhável (`204 No Content`).
   - `GET /api/v1/plans/{planId}/export/whatsapp`: retorna `WhatsAppExportResponse` (`headline`, `text`, `notes`) com lista agrupada por **Setor de Mercado**, **Roteiro Culinário** (se existir para o plano) e aviso educativo CFN.
   - `GET /api/v1/plans/{planId}/export/pdf`: retorna `application/pdf` (`byte[]`, cabeçalho `%PDF-1.4`) com resumo da semana, lista por setor, roteiro culinário (se existir) e aviso educativo CFN.
3. **Endpoint Público (`SecurityConfig`: `GET /api/v1/shared/**` `permitAll()`):**
   - `GET /api/v1/shared/{shareToken}`: retorna `SharedPlanResponse` com título do plano, objetivo, `headline`, totais financeiros/proteicos/calóricos, itens da lista de compras, despensa utilizada, roteiro culinário (se houver) e `notes` com aviso educativo CFN.
   - **Privacidade:** nunca expõe `userId`, `email`, `name` do usuário ou dados da conta.

## Seams de Teste (TDD)
1. **Unitário (`WeeklyPlanExportServiceTest`):**
   - Formatação WhatsApp agrupada por **Setor de Mercado**, inclusão de **Roteiro Culinário** quando presente e aviso educativo CFN obrigatório.
   - Geração de PDF válido (`%PDF-1.4` e `%%EOF`).
   - Geração/reuso idempotente de `shareToken` seguro e isolamento anti-IDOR (`404` em plano de outro usuário).
2. **Integração HTTP (`WeeklyPlanShareAndExportIntegrationTest`):**
   - `401 ProblemDetail` sem JWT em `POST /share`, `GET /export/whatsapp`, `GET /export/pdf`.
   - `POST /api/v1/plans/{planId}/share` -> `GET /api/v1/shared/{shareToken}` acessível **sem JWT** retornando `200 OK` sem dados pessoais do usuário.
   - `404 ProblemDetail` para token inexistente e para User B tentando compartilhar/exportar plano do User A.
   - `GET /export/whatsapp` (`200 OK`, aviso CFN + setores) e `GET /export/pdf` (`200 OK`, `Content-Type: application/pdf`, assinatura `%PDF-`).
   - `DELETE /share` revoga acesso público (`GET /api/v1/shared/{shareToken}` passa a retornar `404`).
