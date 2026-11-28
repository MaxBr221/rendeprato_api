# RendePrato

Planejador alimentar e otimizador de compras saudáveis pelo orçamento real em Reais (`R$`), focado em fazer o dinheiro e os nutrientes renderem antes de o usuário ir ao supermercado.

## Language

**Alimento Comprável**:
Ingrediente vendido no supermercado em uma **Unidade Comercial** com **Preço de Referência** e **Setor de Mercado**, elegível para compor uma **Cesta Semanal**.
_Avoid_: Produto genérico, prato pronto, item TACO bruto

**Referência TACO**:
Registro oficial de composição nutricional por 100g da Tabela Brasileira de Composição de Alimentos (NEPA/UNICAMP), usado como base nutricional para cada **Alimento Comprável** e futuras receitas.
_Avoid_: Tabela genérica, alimento de mercado

**Unidade Comercial**:
Embalagem ou medida padrão em que o consumidor adquire um **Alimento Comprável** no mercado (ex.: `1 kg`, `pacote 500g`, `cartela 20 un.`), associada ao seu peso equivalente em gramas.
_Avoid_: Porção servida, medida caseira

**Preço de Referência**:
Valor médio estimado em Reais (`R$`) de uma **Unidade Comercial** de um **Alimento Comprável** utilizado quando não há **Preço Personalizado**.
_Avoid_: Preço tabelado, preço fixo

**Preço Personalizado**:
Valor em Reais (`R$`) informado por um visitante em uma simulação pontual ou salvo de forma persistente por um **Usuário** para substituir o **Preço de Referência** de um **Alimento Comprável** conforme o preço real da prateleira da sua região, prevalecendo o valor pontual da simulação quando ambos estiverem presentes.
_Avoid_: Desconto manual, override

**Proteína por Real**:
Quantidade de gramas de proteína entregue por cada `R$ 1,00` gasto em um **Alimento Comprável**, calculada sobre sua **Unidade Comercial**.
_Avoid_: Score proteico, índice fitness

**Setor de Mercado**:
Área física do supermercado (`Açougue e Ovos`, `Hortifruti`, `Mercearia`, `Laticínios`) usada para agrupar os itens da **Cesta Semanal** durante a compra.
_Avoid_: Departamento, corredor

**Restrição Alimentar**:
Filtro informado pelo usuário que exclui qualquer **Alimento Comprável** marcado com a tag correspondente durante a simulação da **Cesta Semanal** ou listagem do catálogo, abrangendo restrições alimentares (`lactose`, `gluten`, `carne`, `ovo`, `peixe`, `amendoim`, `leite`) e tags nutricionais educativas (`alto_sodio`, `alto_indice_glicemico`, `acucar_adicionado`) sem caráter de prescrição médica.
_Avoid_: Prescrição médica, diagnóstico clínico

**Cesta Semanal**:
Seleção otimizada de itens de **Alimento Comprável** e respectivas quantidades para 7 dias que respeita o orçamento semanal em Reais (`R$`), o objetivo nutricional, a **Despensa** e cada **Restrição Alimentar**.
_Avoid_: Dieta clínica, carrinho de e-commerce

**Despensa**:
Conjunto de quantidades em gramas de itens de **Alimento Comprável** que a pessoa já possui em casa (informado pontualmente na simulação ou salvo de forma persistente pelo **Usuário**), cujos nutrientes contam na **Cesta Semanal** a custo zero sem gerar recompra desnecessária.
_Avoid_: Estoque comercial, inventário

**Usuário**:
Pessoa cadastrada na plataforma que possui credenciais próprias, papel de acesso e **Preferências Nutricionais** salvas, mantendo acesso anônimo preservado para a primeira simulação.
_Avoid_: Cliente, aluno, paciente

**Preferências Nutricionais**:
Configurações padrão salvas pelo **Usuário** (orçamento semanal, objetivo, meta diária de proteína e cada **Restrição Alimentar**) usadas como base em suas simulações.
_Avoid_: Ficha clínica, prescrição

**Sessão Autenticada**:
Vínculo de acesso de um **Usuário** após login ou cadastro, composto por um token curto de autorização e um token renovável revogável para manter a continuidade entre acessos.
_Avoid_: Login permanente, cookie anônimo
