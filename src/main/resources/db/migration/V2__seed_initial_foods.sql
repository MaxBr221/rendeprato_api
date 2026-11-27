-- Carga inicial de referencia para o MVP (alimentos populares brasileiros).
-- Base preparada para ser expandida/atualizada via importador da Tabela TACO completa (UNICAMP).
INSERT INTO foods (
    name, category, market_section,
    kcal_per_100g, protein_per_100g, carbs_per_100g, fat_per_100g, fiber_per_100g,
    unit_label, unit_grams, default_price_brl, restriction_tags
) VALUES
('Peito de frango sem pele', 'PROTEINA', 'ACOUGUE_OVOS', 159.00, 32.00, 0.00, 2.50, 0.00, '1 kg', 1000, 21.90, 'carne'),
('Sobrecoxa de frango sem pele', 'PROTEINA', 'ACOUGUE_OVOS', 162.00, 20.00, 0.00, 8.80, 0.00, '1 kg', 1000, 14.90, 'carne'),
('Ovo de galinha inteiro', 'PROTEINA', 'ACOUGUE_OVOS', 143.00, 13.00, 1.60, 8.90, 0.00, 'cartela 20 un.', 1000, 16.90, 'ovo'),
('Acém bovino moído', 'PROTEINA', 'ACOUGUE_OVOS', 212.00, 26.70, 0.00, 10.90, 0.00, '1 kg', 1000, 32.90, 'carne'),
('Lombo suíno', 'PROTEINA', 'ACOUGUE_OVOS', 176.00, 22.60, 0.00, 8.80, 0.00, '1 kg', 1000, 23.90, 'carne'),
('Sardinha em lata drenada', 'PROTEINA', 'MERCEARIA', 208.00, 24.60, 0.00, 11.50, 0.00, 'lata 125g', 125, 5.90, 'peixe'),
('Leite desnatado UHT', 'PROTEINA', 'LATICINIOS', 34.00, 3.40, 4.90, 0.10, 0.00, 'caixa 1 L', 1000, 5.49, 'lactose,leite'),
('Proteína de soja texturizada', 'PROTEINA', 'MERCEARIA', 336.00, 50.00, 30.00, 1.50, 16.00, 'pacote 400g', 400, 7.90, ''),

('Feijão carioca cru', 'LEGUMINOSA', 'MERCEARIA', 329.00, 20.00, 61.20, 1.30, 8.50, 'pacote 1 kg', 1000, 7.90, ''),
('Lentilha seca', 'LEGUMINOSA', 'MERCEARIA', 339.00, 23.20, 62.00, 0.80, 10.80, 'pacote 500g', 500, 8.50, ''),

('Arroz branco tipo 1 cru', 'CARBOIDRATO', 'MERCEARIA', 358.00, 7.20, 78.80, 0.30, 1.60, 'pacote 1 kg', 1000, 6.49, ''),
('Flocão de milho (cuscuz)', 'CARBOIDRATO', 'MERCEARIA', 350.00, 7.50, 77.00, 1.20, 3.00, 'pacote 500g', 500, 2.99, ''),
('Aveia em flocos', 'CARBOIDRATO', 'MERCEARIA', 394.00, 13.90, 66.60, 8.50, 9.10, 'pacote 500g', 500, 7.49, 'gluten'),
('Batata-doce', 'CARBOIDRATO', 'HORTIFRUTI', 77.00, 0.60, 18.40, 0.10, 2.20, '1 kg', 1000, 5.99, ''),
('Macarrão comum', 'CARBOIDRATO', 'MERCEARIA', 371.00, 10.00, 77.90, 1.30, 2.90, 'pacote 500g', 500, 4.49, 'gluten'),

('Cenoura', 'VEGETAL', 'HORTIFRUTI', 34.00, 1.30, 7.70, 0.20, 3.20, '1 kg', 1000, 4.99, ''),
('Repolho verde', 'VEGETAL', 'HORTIFRUTI', 17.00, 0.90, 3.90, 0.10, 1.90, 'unidade ~1,2 kg', 1200, 4.50, ''),
('Tomate', 'VEGETAL', 'HORTIFRUTI', 15.00, 1.10, 3.10, 0.20, 1.20, '1 kg', 1000, 6.99, ''),

('Banana prata', 'FRUTA', 'HORTIFRUTI', 98.00, 1.30, 26.00, 0.10, 2.00, '1 kg', 1000, 6.49, ''),
('Maçã fuji', 'FRUTA', 'HORTIFRUTI', 56.00, 0.30, 15.20, 0.00, 1.30, '1 kg', 1000, 8.99, ''),

('Amendoim torrado sem casca', 'GORDURA_BOA', 'MERCEARIA', 567.00, 25.80, 16.10, 49.20, 8.50, 'pacote 500g', 500, 9.90, 'amendoim'),
('Azeite de oliva extravirgem', 'GORDURA_BOA', 'MERCEARIA', 884.00, 0.00, 0.00, 100.00, 0.00, 'garrafa 250ml', 230, 21.90, '');
