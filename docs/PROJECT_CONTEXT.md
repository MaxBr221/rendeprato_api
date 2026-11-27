# RendePrato — Contexto Completo do Projeto

> Documento vivo com todas as decisões de produto, posicionamento, pesquisa de mercado, arquitetura e pontos em aberto definidos durante a concepção do projeto (Novembro/2026).

---

## 1. Visão e Propósito

**RendePrato** é um SaaS brasileiro de **planejamento alimentar e otimização de compras saudáveis pelo orçamento real em Reais (R$)**.

- **Tese central:** Unir **lucro recorrente** com **impacto social real na saúde e economia doméstica**.
- **Posicionamento ("O Anti-Contador de Calorias"):** Aplicativos tradicionais entram *depois* da cozinha perguntando *"quantas calorias tem nesse prato?"*. O **RendePrato** entra **antes de ir ao supermercado**:
  - **Entrada:** Orçamento semanal (ex.: R$ 130/semana), objetivo (hipertrofia, emagrecimento ou economia saudável), restrições alimentares/clínicas (sem glúten, sem lactose, vegetariano, baixo sódio/açúcar) e itens que já estão na despensa (+ foto opcional do encarte de promoções da semana).
  - **Saída:** Cesta otimizada pelo custo por nutriente/grama de proteína (`proteína / R$`), cardápio brasileiro realista com comida acessível, lista de compras agrupada por setor do mercado e botão de troca econômica em 1 clique.

### Aviso Regulatório (CFN / Saúde)
No mercado B2C, o sistema deve ser posicionado explicitamente como **ferramenta de planejamento financeiro de compras, organização de despensa e educação alimentar** (não substitui prescrição clínica individualizada de nutricionista). No plano B2B futuro, nutricionistas e consultorias podem usar o motor para gerar listas econômicas dentro do orçamento dos pacientes.

---

## 2. Decisão de Marca e Verificações Realizadas

- **Nome escolhido:** `RendePrato`
- **Por que venceu os demais:**
  - `NutriBolso`: descartado porque já existe o app brasileiro **Nutri de Bolso** (`nutridebolso.app.br`, foco em foto do prato/calorias a R$ 24,90/mês).
  - `CestaFit`: descartado como marca principal porque "cesta fit" já é fortemente associado no Google/Instagram a floriculturas e cestas de café da manhã de presente, além de restringir a comunicação apenas ao público fitness e unir termos descritivos mais difíceis no INPI.
  - `DespensaReal`: soava mais como controle de estoque doméstico do que planejamento nutricional e rendimento financeiro.
  - `RendePrato`: comunica dinheiro que rende, marmitas que rendem e treino/saúde que rendem — sem conflito direto encontrado nas buscas web nacionais.
- **Domínio `.com.br`:** Consulta via RDAP oficial do Registro.br para `rendeprato.com.br` retornou **HTTP 404** (não encontrado como domínio ativo registrado em 25/11/2026; confirmar diretamente em `registro.br` antes da compra).
- **INPI (`busca.inpi.gov.br/pePI/`):** Nas buscas indexadas na web não foram encontrados registros de marca sob `"RendePrato"` ou `"Rende Prato"`. **Pendência prática:** realizar consulta direta dentro do portal oficial do INPI (classes de Nice **9**, **42** e **44**, incluindo busca por radical/fonética) antes do depósito definitivo da marca.

---

## 3. Inteligência Competitiva (Pesquisa de Mercado)

Concorrentes mapeados em Novembro/2026 e por que existe brecha clara para o `RendePrato`:
- **Nutri de Bolso (`nutridebolso.app.br`), FatSecret Brasil, MyFitnessPal, Tecnonutri:** Focam em registro de refeições, contagem de calorias e fotos do prato — não otimizam compras pelo orçamento em Reais no supermercado brasileiro.
- **Eat This Much / Budget Bytes:** Referências internacionais (Eat This Much com automação de cardápios; Budget Bytes com receitas de baixo custo nos EUA), não adaptadas à realidade de preços, cortes e alimentos populares do Brasil.
- **Cesta Clara (`cestaclara.com.br`):** Focado em leitura de NFC-e para histórico/comparação de gastos no mercado, sem planejamento nutricional/fitness ou cardápio.

**Grande diferencial ("Fator Uau" sem scraping frágil):**
Em vez de tentar raspar sites de supermercados (bloqueados por anti-bot/Cloudflare), o RendePrato usa:
1. Base nutricional oficial brasileira (**Tabela TACO — UNICAMP**) armazenada localmente no PostgreSQL;
2. Tabela regional de preços editável com 1 toque pelo usuário;
3. **Leitor de Foto de Encarte/Panfleto com IA multimodal (Gemini)** para adaptar a semana às promoções reais do mercado do bairro.

---

## 4. Modelo de Negócio Planejado

1. **Camada Gratuita (Isca Viral):** 1 geração completa grátis com card visual compartilhável (*"Minha semana saudável com Xg de proteína gastando R$ 130"* para Reels/TikTok/WhatsApp).
2. **Plano Pro B2C (estimativa inicial):** R$ 19,90/mês ou R$ 149/ano — gerações ilimitadas, leitor de encarte semanal, aproveitamento de despensa ("o que já tenho em casa"), filtros de restrições alimentares e modo mercado dinâmico.
3. **Plano Profissional B2B (futuro):** R$ 99 a R$ 199/mês para nutricionistas e personais gerarem listas de compras econômicas personalizadas para seus clientes.

---

## 5. Arquitetura Multi-Repositório e Stack Definida

Estrutura separada em **dois repositórios independentes**:

### Repositório 1: `rendeprato-api` (Backend — este repositório)
- **Linguagem / Framework:** Java 21 LTS + Spring Boot 3.4 + Maven
- **Banco de Dados:** PostgreSQL (local via Docker Compose + versionamento com Flyway)
- **Camada de IA:** Google Gemini API (`com.google.genai:google-genai`, modelo estável recomendado `gemini-3.8-flash`)
  - **Regra arquitetural inegociável:** Toda matemática nutricional (TACO) e financeira (`BigDecimal` em R$) roda de forma **determinística em Java**. A IA nunca inventa preços nem calorias; ela atua na leitura multimodal de encartes/despensa e na combinação culinária de receitas com base estrita na lista já calculada.
- **Contrato com Frontend:** Springdoc OpenAPI (`/v3/api-docs` e `/swagger-ui.html`) para gerar tipos TypeScript no frontend.
- **Arquitetura interna:** Monólito Modular (`food`, `planner`, `flyer`, `plan`, `auth`, `config`, `common`).

### Repositório 2: `rendeprato-web` (Frontend — próximo repositório)
- **Stack:** Vite + React + TypeScript + Tailwind CSS
- **Gerenciamento de dados:** TanStack Query + tipos gerados do OpenAPI da `rendeprato-api`
- **Experiência alvo:** Mobile-first / PWA para uso rápido no corredor do supermercado e na cozinha.

---

## 6. Pontos de Escopo em Aberto (para refinar ao longo do MVP)

Estes 5 pontos ainda estão em aberto para decisão conjunta conforme evoluímos o código:
1. **Público da V1:** Começar restrito a 1 pessoa (com filtros simples de restrição) ou já permitir múltiplas pessoas da mesma casa na lista?
2. **Leitor de Encarte (Gemini):** Entrar já na V1 como diferencial de lançamento ou ficar para V1.1 após validar a tabela de preços editável?
3. **Formato do Cardápio:** 7 dias completos (café, almoço, lanche, jantar) ou foco inicial em preparo em lote / marmitas da semana (almoço e jantar)?
4. **Atrito e Cobrança na V1:** Liberar 1 simulação sem login (pedindo JWT apenas para salvar/editar) e quando plugar gateway de pagamento PIX/cartão (Asaas / Mercado Pago)?
5. **Bibliotecas adicionais:** Preferência por bibliotecas no React (ex.: shadcn/ui, Zustand, Zod) e convenções no Spring (ex.: Records Java 21 vs Lombok, MapStruct).

---

## 7. Referências de Dados para Próximos Passos

- **Tabela TACO (UNICAMP):** Bases limpas abertas no GitHub citadas para futura importação completa (ex.: `brolesi/taco`, `marcelosanto/tabela_taco`). No momento, a migration `V2` contém uma carga inicial curada de alimentos brasileiros básicos para viabilizar os testes imediatos da API.
