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

**Troca Econômica**:
Substituição de um **Alimento Comprável** presente na **Cesta Semanal** por outro ativo da mesma categoria que respeite cada **Restrição Alimentar** e mantenha o planejamento dentro do orçamento semanal em Reais (`R$`), preservando os demais itens escolhidos e recalculando os totais financeiros e nutricionais.
_Avoid_: Substituição aleatória, prescrição clínica de equivalentes

**Plano Semanal**:
Registro persistido de uma **Cesta Semanal** e de sua eventual **Despensa** vinculada a um **Usuário** ao longo do histórico de semanas (em estado ativo ou concluído), preservando quantidades, preços praticados e totais financeiros e nutricionais recalculáveis.
_Avoid_: Pedido de e-commerce, prescrição clínica fechada

**Modo Mercado**:
Uso interativo de um **Plano Semanal** ativo dentro do supermercado no qual o **Usuário** marca itens colocados no carrinho e ajusta preços ou quantidades reais de gôndola, acompanhando separadamente o valor já no carrinho e o total previsto frente ao orçamento.
_Avoid_: Checkout de pagamento, compra online

**Roteiro Culinário**:
Organização prática das refeições da semana ou do preparo em lote de marmitas gerada a partir estritamente dos itens de **Alimento Comprável** presentes em um **Plano Semanal** salvo, sem inventar ou recalcular preços nem calorias.
_Avoid_: Cardápio livre, prescrição de dieta clínica

**Encarte Promocional**:
Imagem de folheto ou anúncio de supermercado enviada pelo **Usuário** para extração multimodal de produtos, preços e unidades comerciais, gerando sugestões de vínculo com **Alimento Comprável**, **Preço Personalizado** e prioridade promocional para revisão antes da simulação da **Cesta Semanal**.
_Avoid_: Cupom fiscal contábil, tabela de preços oficial do mercado

**Perfil Familiar**:
Conjunto opcional de moradores informados na simulação da **Cesta Semanal** (`householdSize` e/ou `householdProfiles`), cujas metas nutricionais são somadas e cujas **Restrições Alimentares** são unidas para gerar uma lista de compras única consolidada em **Unidades Comerciais** inteiras dentro do orçamento familiar total.
_Avoid_: Carrinhos separados por pessoa, divisão clínica individualizada de pratos

**Resumo Compartilhável**:
Snapshot público somente leitura de um **Plano Semanal** acessado por token aleatório sem expor dados pessoais do **Usuário**, acompanhado de exportação formatada para WhatsApp e PDF com lista por **Setor de Mercado**, eventual **Roteiro Culinário** e aviso educativo CFN.
_Avoid_: Perfil público do usuário, exposição de e-mail ou credenciais

**Assinatura**:
Vínculo comercial de um **Usuário** ao nível `FREE` (sujeito a **Cota Mensal**) ou `PRO` (acesso ilimitado, incluindo período de carência em caso de inadimplência `PAST_DUE` antes do rebaixamento automático).
_Avoid_: Sessão autenticada, perfil de restrições

**Cota Mensal**:
Limite mensal por competência UTC de gerações de **Roteiro Culinário**, leituras de **Encarte Promocional** e gravações de **Plano Semanal** aplicável ao **Usuário** em nível efetivo `FREE`, bloqueando excedentes com HTTP `402` sem contabilizar acertos de cache ou falhas técnicas.
_Avoid_: Rate limiting por segundo/minuto, bloqueio de simulação anônima

**Checkout de Assinatura**:
Sessão de cobrança recorrente B2C iniciada pelo **Usuário** (`MONTHLY` R$ 19,90 ou `ANNUAL` R$ 149,00) via `PIX` ou `CREDIT_CARD` em um gateway externo desacoplado, gerando dados de pagamento enquanto aguarda confirmação assíncrona por **Evento de Webhook**.
_Avoid_: Ativação gratuita direta de PRO, armazenamento de número bruto de cartão

**Evento de Webhook**:
Notificação assinada enviada pelo gateway de pagamento e processada de forma idempotente pelo servidor para confirmar pagamentos, iniciar carência por inadimplência (`PAST_DUE`) ou cancelar a **Assinatura** do **Usuário**.
_Avoid_: Reprocessamento duplicado em retentativas, confiança sem validação de segredo

**Usuário**:
Pessoa cadastrada na plataforma que possui credenciais próprias, papel de acesso e **Preferências Nutricionais** salvas, mantendo acesso anônimo preservado para a primeira simulação.
_Avoid_: Cliente, aluno, paciente

**Preferências Nutricionais**:
Configurações padrão salvas pelo **Usuário** (orçamento semanal, objetivo, meta diária de proteína e cada **Restrição Alimentar**) usadas como base em suas simulações.
_Avoid_: Ficha clínica, prescrição

**Sessão Autenticada**:
Vínculo de acesso de um **Usuário** após login ou cadastro, composto por um token curto de autorização e um token renovável revogável para manter a continuidade entre acessos.
_Avoid_: Login permanente, cookie anônimo
