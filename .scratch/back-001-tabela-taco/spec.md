Status: ready-for-agent

# BACK-001: Carga completa da Tabela TACO (UNICAMP)

## Problem Statement

Hoje o catálogo do RendePrato possui apenas 22 itens iniciais de demonstração sem vínculo rastreável com a Tabela Brasileira de Composição de Alimentos (NEPA/UNICAMP). Isso limita a variedade da **Cesta Semanal**, reduz as opções para quem possui **Restrição Alimentar** e deixa a plataforma sem a base oficial completa de **Referência TACO** necessária para consulta nutricional e futura geração de receitas.

## Solution

Importar integralmente os 597 registros oficiais da **Referência TACO** (4ª edição NEPA/UNICAMP) para consulta paginada na API e expandir o catálogo de **Alimento Comprável** para cerca de 100 ingredientes populares de supermercado brasileiro vinculados à **Referência TACO**, preservando integralmente os 22 itens originais, suas identidades e a retrocompatibilidade dos contratos consumidos pelo frontend.

## User Stories

1. Como visitante simulando uma **Cesta Semanal**, quero que o otimizador conte com uma variedade ampla de opções de **Alimento Comprável** em todas as categorias e cada **Setor de Mercado**, para receber listas realistas e variadas dentro do meu orçamento.
2. Como pessoa com **Restrição Alimentar** (sem lactose, sem glúten, sem carne, sem ovo, sem peixe ou sem amendoim), quero ter diversas alternativas de proteínas, carboidratos, leguminosas, frutas, vegetais e gorduras boas no catálogo, para que minha cesta continue equilibrada mesmo excluindo grupos inteiros.
3. Como usuário consultando o catálogo no aplicativo web, quero continuar vendo cada **Alimento Comprável** com **Unidade Comercial**, peso em gramas, **Preço de Referência** e **Proteína por Real**, sem quebra de compatibilidade na tela atual.
4. Como usuário buscando um ingrediente específico no catálogo, quero filtrar itens de **Alimento Comprável** por trecho do nome (ignorando maiúsculas/minúsculas e combinando opcionalmente com categoria), para localizar rapidamente alimentos para ajuste de **Preço Personalizado**.
5. Como usuário comparando o ranking de **Proteína por Real**, quero poder limitar opcionalmente a quantidade de itens retornados (ex.: top 5 ou top 10) ou receber a lista completa por padrão.
6. Como consumidor ou módulo futuro de receitas, quero consultar de forma paginada e filtrável os 597 itens oficiais da **Referência TACO** (incluindo alimentos crus e preparações), buscando por nome ou grupo alimentar da UNICAMP.
7. Como mantenedor do sistema, quero que todo **Alimento Comprável** com equivalente na TACO carregue o código oficial da **Referência TACO** correspondente (no estado de compra), garantindo rastreabilidade científica dos macronutrientes por 100g; itens sem equivalente ficam com código nulo como exceção documentada no ADR-0001.

## Implementation Decisions

- **Separação entre Referência TACO e Alimento Comprável (conforme ADR-0001):** Os 597 registros oficiais da UNICAMP ficam armazenados em tabela dedicada de **Referência TACO** (contendo código oficial `1..597`, descrição, grupo TACO e composição nutricional por 100g incluindo calorias, proteínas, carboidratos, lipídios, fibras e sódio em mg). Valores marcados na TACO original como `"NA"`, `"Tr"` ou vazios são normalizados deterministicamente para zero numérico com duas casas decimais.
- **Preservação e expansão do catálogo comprável:** As migrations anteriores permanecem imutáveis. Novas migrations adicionam o vínculo com o código da **Referência TACO** na entidade de **Alimento Comprável**, associam os 22 alimentos iniciais aos seus códigos TACO equivalentes mantendo seus IDs e nomes originais intactos, e inserem novos itens compráveis (~80+ novos itens, totalizando ~100+ itens ativos) com **Unidade Comercial**, gramatura (`> 0`), **Preço de Referência** (`> 0`), **Setor de Mercado** e tags de **Restrição Alimentar**.
- **Contratos HTTP retrocompatíveis:**
  - A listagem de **Alimento Comprável** mantém o retorno em lista direta para não quebrar o frontend existente, aceitando filtro opcional por categoria e busca textual opcional por nome (`q`), além de expor o código da **Referência TACO** em cada item.
  - O ranking de **Proteína por Real** mantém o retorno em lista direta ordenada de forma decrescente, aceitando parâmetro opcional `limit` validado (`>= 1`).
  - Um novo endpoint dedicado de **Referência TACO** expõe consulta paginada (`page`, `size` limitado de 1 a 100, filtro textual `q` e filtro opcional por grupo TACO) retornando metadados de paginação e a lista da página.
- **Erros padronizados:** Parâmetros inválidos de paginação ou limite retornam HTTP 400 no formato `ProblemDetail` já adotado pela API.

## Testing Decisions

- Um bom teste verifica comportamento observável através das interfaces públicas da aplicação (respostas HTTP, contratos JSON e invariantes dos dados migrados), sem acoplar a detalhes privados de implementação.
- **Seam único principal acordado:** Testes de integração HTTP (`MockMvc`) sobre o banco migrado automaticamente pelo Flyway em modo de compatibilidade PostgreSQL com validação de schema JPA ativa (`ddl-auto: validate`), complementando os testes unitários existentes do otimizador.
- Casos cobertos nesse seam:
  - Contagem exata dos 597 registros da **Referência TACO**, valores nutricionais conhecidos de itens oficiais, paginação, filtros por nome/grupo e validação de parâmetros inválidos.
  - Preservação dos 22 itens iniciais da carga original (IDs, nomes e funcionamento com **Preço Personalizado**), presença de `~100+` itens ativos de **Alimento Comprável** distribuídos em todas as categorias e setores, invariantes `unitGrams > 0` e `defaultPriceBrl > 0`, vínculo válido com a **Referência TACO**, filtro por `q` + `category` e `limit` no ranking.
  - Simulação de **Cesta Semanal** sobre o catálogo expandido respeitando teto em Reais (`BigDecimal`) e múltiplas tags de **Restrição Alimentar**.

## Out of Scope

- Tags clínicas de baixo sódio e baixo açúcar no filtro do simulador (escopo do `BACK-002`, embora o sódio por 100g já fique preservado na **Referência TACO**).
- Persistência de **Preço Personalizado** por usuário autenticado (`BACK-004`).
- Mudanças na interface do repositório frontend `rendeprato-web`.

## Further Notes

- Os dados da **Referência TACO** provêm da 4ª edição oficial do NEPA/UNICAMP (espelhados a partir da base aberta estruturada `marcelosanto/tabela_taco`).
