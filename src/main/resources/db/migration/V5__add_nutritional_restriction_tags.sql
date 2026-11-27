-- Adiciona tags nutricionais educativas baseadas na Referencia TACO (BACK-002).
-- alto_sodio: Alimentos Compraveis vinculados a TACO com sodium_mg_per_100g >= 250.00 mg.
-- alto_indice_glicemico: carboidratos refinados / amidos de rapida absorcao e baixa fibra.

UPDATE foods SET restriction_tags = 'peixe,alto_sodio' WHERE name = 'Sardinha em lata drenada';
UPDATE foods SET restriction_tags = 'amendoim,alto_sodio' WHERE name = 'Amendoim torrado sem casca';
UPDATE foods SET restriction_tags = 'peixe,alto_sodio' WHERE name = 'Atum ralado em conserva';
UPDATE foods SET restriction_tags = 'lactose,leite,alto_sodio' WHERE name = 'Leite em pó desnatado';
UPDATE foods SET restriction_tags = 'lactose,leite,alto_sodio' WHERE name = 'Queijo ricota fresca';
UPDATE foods SET restriction_tags = 'lactose,leite,alto_sodio' WHERE name = 'Queijo muçarela fatiado';
UPDATE foods SET restriction_tags = 'alto_sodio' WHERE name = 'Ervilha em conserva drenada';
UPDATE foods SET restriction_tags = 'gluten,alto_sodio' WHERE name = 'Pão de forma integral';
UPDATE foods SET restriction_tags = 'gluten,alto_sodio' WHERE name = 'Pão de forma de aveia';

UPDATE foods SET restriction_tags = 'alto_indice_glicemico' WHERE name = 'Arroz branco tipo 1 cru';
UPDATE foods SET restriction_tags = 'alto_indice_glicemico' WHERE name = 'Arroz branco tipo 2 cru';
UPDATE foods SET restriction_tags = 'gluten,alto_indice_glicemico' WHERE name = 'Macarrão comum';
UPDATE foods SET restriction_tags = 'alto_indice_glicemico' WHERE name = 'Farinha de arroz';
UPDATE foods SET restriction_tags = 'alto_indice_glicemico' WHERE name = 'Amido de milho';
UPDATE foods SET restriction_tags = 'alto_indice_glicemico' WHERE name = 'Farinha de mandioca crua';
UPDATE foods SET restriction_tags = 'alto_indice_glicemico' WHERE name = 'Goma de tapioca (fécula)';
UPDATE foods SET restriction_tags = 'alto_indice_glicemico' WHERE name = 'Batata inglesa';
