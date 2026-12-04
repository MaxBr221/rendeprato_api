# Spec — BACK-015: Gateway de Pagamento PIX + Cartão (Asaas / Mercado Pago)

## Objetivo
Implementar checkout recorrente B2C (**PRO Mensal** R$ 19,90 / 30 dias e **PRO Anual** R$ 149,00 / 365 dias) via **PIX** e **Cartão de Crédito** atrás da interface desacoplada `PaymentGatewayClient` (com adaptador HTTP padrão para **Asaas** via `RestClient`), além de webhook autenticado e idempotente (`POST /api/v1/billing/webhooks/asaas`) que confirma, coloca em carência (`PAST_DUE`) ou cancela a **Assinatura** no `BillingService`.

## Decisões de Arquitetura
1. **Migration (`V13__create_payment_checkout_and_webhooks.sql`):**
   - `payment_checkouts`: `id`, `user_id` FK (`ON DELETE CASCADE`), `provider`, `external_subscription_id`, `external_payment_id`, `billing_cycle` (`MONTHLY`/`ANNUAL`), `payment_method` (`PIX`/`CREDIT_CARD`), `amount_brl` (`CHECK (amount_brl > 0)`), `status` (`PENDING`/`CONFIRMED`/`FAILED`/`CANCELED`/`REFUNDED`), `checkout_url`, `pix_copy_paste`, `pix_qr_code_base64`, `created_at`, `updated_at`, com `CONSTRAINT uq_payment_checkouts_provider_payment UNIQUE (provider, external_payment_id)` e índices para `(user_id, created_at DESC)` e `(provider, external_subscription_id, created_at DESC)`.
   - `payment_webhook_events`: `id`, `provider`, `external_event_id`, `event_type`, `external_payment_id`, `external_subscription_id`, `processing_outcome`, `processed_at`, com `CONSTRAINT uq_payment_webhook_provider_event UNIQUE (provider, external_event_id)` e índice parcial/lookup `(provider, external_payment_id, processing_outcome)`.
2. **Preços Autoritativos e Contratos (`billing/`):**
   - `BillingCycle`: `MONTHLY` (`R$ 19.90`, `30` dias) e `ANNUAL` (`R$ 149.00`, `365` dias). O servidor sempre define valor e ciclo, ignorando qualquer valor enviado pelo cliente.
   - `PaymentMethod`: `PIX`, `CREDIT_CARD`.
   - Interface `PaymentGatewayClient` + adaptador `AsaasPaymentGatewayClient` (`config`: `PaymentGatewayProperties` com prefixo `rendeprato.billing.gateway`, normalizando barra final de `baseUrl`).
   - Quando `ASAAS_API_KEY` estiver ausente ou o provedor falhar/retornar PIX sem código copia-e-cola, `AsaasPaymentGatewayClient` executa compensação best-effort (`DELETE /subscriptions/{id}`) caso já tenha criado assinatura parcial e lança `ServiceUnavailableException` (`503 ProblemDetail`).
3. **Endpoints e Concorrência:**
   - `POST /api/v1/billing/checkout` (JWT Bearer): recebe `{ billingCycle, paymentMethod, cpfCnpj? }`, valida via Bean Validation (`cpfCnpj` vazio ou 11/14 dígitos numéricos), chama `PaymentGatewayClient` fora de transação DB, revalida `lockedUser.isActive()` com lock pessimista e persiste `PaymentCheckout` retornando `201 Created`.
   - `POST /api/v1/billing/webhooks/asaas` (`SecurityConfig` `permitAll()`, sem exigir JWT de usuário):
     - Autentica **antes** da validação Bean Validation (`Validator`) para não expor validações de payload a callers não autenticados: requer `rendeprato.billing.gateway.webhook-token` configurado (`503`) e compara o header `asaas-access-token` com `MessageDigest.isEqual` em tempo constante (`401 ProblemDetail` se ausente/inválido).
     - Mantém hierarquia estrita de locks (`users` -> `payment_checkouts` / `user_subscriptions` -> `payment_webhook_events`) e revalida idempotência após adquirir o lock.
     - Idempotência dupla: reenvios do mesmo `(provider, external_event_id)` retornam `200 OK` com `alreadyProcessed = true`; eventos distintos sobre o mesmo `external_payment_id` já confirmado (ex.: `PAYMENT_CONFIRMED` seguido de `PAYMENT_RECEIVED`) retornam `ALREADY_CONFIRMED_FOR_PAYMENT` sem estender o ciclo PRO duas vezes.
     - Mapeia eventos:
       - `PAYMENT_CONFIRMED` / `PAYMENT_RECEIVED` -> valida status não terminal (`IGNORED_OUT_OF_ORDER` se `CANCELED`/`REFUNDED`) e valor pago (`IGNORED_UNDERPAID` se `< amountBrl`), marca `CONFIRMED` quando corresponde ao `external_payment_id` exato e chama `billingService.activateProForUser(userId, cycleDays)` (`PRO_ACTIVATED`).
       - `PAYMENT_OVERDUE` -> marca checkout como `FAILED` apenas se corresponder ao `external_payment_id` exato (evitando sobrescrever checkout inicial em renovação vencida) e chama `billingService.markPastDueIfProForUser(userId)` (`MARKED_PAST_DUE` ou `IGNORED_SUBSCRIPTION_STATE` caso já `FREE`/`CANCELED`).
       - `SUBSCRIPTION_DELETED` / `SUBSCRIPTION_INACTIVATED` / `PAYMENT_DELETED` / `PAYMENT_REFUNDED` / `PAYMENT_CHARGEBACK_REQUESTED` -> atualiza para `CANCELED`/`REFUNDED` e chama `billingService.cancelForUser(userId)` (`SUBSCRIPTION_CANCELED`).
       - Usuário inativo/removido (`IGNORED_INACTIVE_USER`), alvo desconhecido (`IGNORED_UNKNOWN_TARGET`) ou evento não mapeado (`IGNORED_EVENT_TYPE`) são registrados de forma idempotente retornando `200 OK`.

## Seams de Teste (TDD)
1. **Unitário (`AsaasPaymentGatewayClientTest`, `PaymentCheckoutServiceTest`, `PaymentWebhookServiceTest`):**
   - `AsaasPaymentGatewayClient`: erro `503` sem `apiKey`, asserts dos payloads JSON em `/customers` e `/subscriptions`, fluxo `MONTHLY/PIX` com QR Code, fluxo `ANNUAL/CREDIT_CARD` sem chamada `/pixQrCode`, compensação `DELETE /subscriptions/{id}` quando `/payments` falha ou PIX vem sem payload.
   - `PaymentCheckoutService`: preço autoritativo no servidor, normalização de `cpfCnpj` em branco e bloqueio de usuário inativo em transação de escrita.
   - `PaymentWebhookService`: segredo inválido `401` antes da validação `{}` (`400` apenas após auth), dedup `PAYMENT_CONFIRMED` + `PAYMENT_RECEIVED` (`ALREADY_CONFIRMED_FOR_PAYMENT`), `IGNORED_UNDERPAID`, `IGNORED_OUT_OF_ORDER`, `IGNORED_INACTIVE_USER`, `IGNORED_EVENT_TYPE`, `IGNORED_UNKNOWN_TARGET`, `IGNORED_SUBSCRIPTION_STATE`, `PAYMENT_REFUNDED`, resolução via `externalReference`, e preservação do checkout inicial em `PAYMENT_OVERDUE` de cobrança futura.
2. **Integração HTTP (`PaymentGatewayIntegrationTest` com `@MockitoBean PaymentGatewayClient` + `PostgresCriticalFlowsIntegrationTest` em PostgreSQL 16):**
   - Checkout anônimo `401`, validação `400` para `cpfCnpj` inválido, `201 Created` para `MONTHLY/PIX` (`R$ 19.90`) e `ANNUAL/CREDIT_CARD` (`R$ 149.00`), propagação `503` do gateway.
   - Webhook `{}` sem token retorna `401` (antes de `400`); payload inválido autenticado retorna `400`; `PAYMENT_CONFIRMED` -> `PRO / ACTIVE`; `PAYMENT_RECEIVED` duplicado por pagamento não estende período; `PAYMENT_OVERDUE` -> `PAST_DUE` (`inGracePeriod = true`); `SUBSCRIPTION_DELETED` -> `FREE / CANCELED`; `PAYMENT_OVERDUE` tardio em usuário `FREE` retorna `200 IGNORED_SUBSCRIPTION_STATE`.
   - PostgreSQL 16 valida V13 (`payment_checkouts`, `payment_webhook_events`) e comportamento fail-closed `503` sem credenciais.
