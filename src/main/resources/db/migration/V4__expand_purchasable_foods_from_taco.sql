-- Vincula os alimentos iniciais da V2 a Referencia TACO e expande o catalogo de Alimentos Compraveis (ADR-0001).
-- Os macros dos itens vinculados passam a refletir o registro TACO no estado de compra (cru/embalado).
-- Excecoes documentadas: 'Leite desnatado UHT' (TACO 457 sem valores publicados -> mantem macros da V2)
-- e 'Proteina de soja texturizada' (sem equivalente na TACO -> taco_code NULL, macros de rotulo da V2).
ALTER TABLE foods ADD COLUMN taco_code INTEGER REFERENCES taco_foods (taco_code);
CREATE INDEX idx_foods_taco_code ON foods (taco_code);

UPDATE foods SET taco_code = 409, kcal_per_100g = 119.16, protein_per_100g = 21.53, carbs_per_100g = 0.00, fat_per_100g = 3.02, fiber_per_100g = 0.00 WHERE name = 'Peito de frango sem pele';
UPDATE foods SET taco_code = 414, kcal_per_100g = 161.80, protein_per_100g = 17.57, carbs_per_100g = 0.00, fat_per_100g = 9.62, fiber_per_100g = 0.00 WHERE name = 'Sobrecoxa de frango sem pele';
UPDATE foods SET taco_code = 489, kcal_per_100g = 143.11, protein_per_100g = 13.03, carbs_per_100g = 1.64, fat_per_100g = 8.90, fiber_per_100g = 0.00 WHERE name = 'Ovo de galinha inteiro';
UPDATE foods SET taco_code = 327, kcal_per_100g = 136.56, protein_per_100g = 19.42, carbs_per_100g = 0.00, fat_per_100g = 5.95, fiber_per_100g = 0.00 WHERE name = 'Acém bovino moído';
UPDATE foods SET taco_code = 433, kcal_per_100g = 175.63, protein_per_100g = 22.60, carbs_per_100g = 0.00, fat_per_100g = 8.77, fiber_per_100g = 0.00 WHERE name = 'Lombo suíno';
UPDATE foods SET taco_code = 319, kcal_per_100g = 284.98, protein_per_100g = 15.94, carbs_per_100g = 0.00, fat_per_100g = 24.05, fiber_per_100g = 0.00 WHERE name = 'Sardinha em lata drenada';
UPDATE foods SET taco_code = 457 WHERE name = 'Leite desnatado UHT';
UPDATE foods SET taco_code = 562, kcal_per_100g = 329.03, protein_per_100g = 19.98, carbs_per_100g = 61.22, fat_per_100g = 1.26, fiber_per_100g = 18.42 WHERE name = 'Feijão carioca cru';
UPDATE foods SET taco_code = 578, kcal_per_100g = 339.14, protein_per_100g = 23.15, carbs_per_100g = 62.00, fat_per_100g = 0.77, fiber_per_100g = 16.94 WHERE name = 'Lentilha seca';
UPDATE foods SET taco_code = 4, kcal_per_100g = 357.79, protein_per_100g = 7.16, carbs_per_100g = 78.76, fat_per_100g = 0.34, fiber_per_100g = 1.64 WHERE name = 'Arroz branco tipo 1 cru';
UPDATE foods SET taco_code = 33, kcal_per_100g = 350.59, protein_per_100g = 7.19, carbs_per_100g = 79.08, fat_per_100g = 1.47, fiber_per_100g = 5.49 WHERE name = 'Flocão de milho (cuscuz)';
UPDATE foods SET taco_code = 7, kcal_per_100g = 393.82, protein_per_100g = 13.92, carbs_per_100g = 66.64, fat_per_100g = 8.50, fiber_per_100g = 9.13 WHERE name = 'Aveia em flocos';
UPDATE foods SET taco_code = 89, kcal_per_100g = 118.24, protein_per_100g = 1.26, carbs_per_100g = 28.20, fat_per_100g = 0.13, fiber_per_100g = 2.57 WHERE name = 'Batata-doce';
UPDATE foods SET taco_code = 40, kcal_per_100g = 371.12, protein_per_100g = 10.00, carbs_per_100g = 77.94, fat_per_100g = 1.30, fiber_per_100g = 2.93 WHERE name = 'Macarrão comum';
UPDATE foods SET taco_code = 110, kcal_per_100g = 34.14, protein_per_100g = 1.32, carbs_per_100g = 7.66, fat_per_100g = 0.17, fiber_per_100g = 3.18 WHERE name = 'Cenoura';
UPDATE foods SET taco_code = 149, kcal_per_100g = 17.12, protein_per_100g = 0.88, carbs_per_100g = 3.86, fat_per_100g = 0.14, fiber_per_100g = 1.89 WHERE name = 'Repolho verde';
UPDATE foods SET taco_code = 157, kcal_per_100g = 15.34, protein_per_100g = 1.10, carbs_per_100g = 3.14, fat_per_100g = 0.17, fiber_per_100g = 1.17 WHERE name = 'Tomate';
UPDATE foods SET taco_code = 182, kcal_per_100g = 98.25, protein_per_100g = 1.27, carbs_per_100g = 25.96, fat_per_100g = 0.07, fiber_per_100g = 2.04 WHERE name = 'Banana prata';
UPDATE foods SET taco_code = 222, kcal_per_100g = 55.52, protein_per_100g = 0.29, carbs_per_100g = 15.15, fat_per_100g = 0.00, fiber_per_100g = 1.35 WHERE name = 'Maçã fuji';
UPDATE foods SET taco_code = 558, kcal_per_100g = 605.78, protein_per_100g = 22.48, carbs_per_100g = 18.70, fat_per_100g = 53.96, fiber_per_100g = 7.76 WHERE name = 'Amendoim torrado sem casca';
UPDATE foods SET taco_code = 260, kcal_per_100g = 884.00, protein_per_100g = 0.00, carbs_per_100g = 0.00, fat_per_100g = 100.00, fiber_per_100g = 0.00 WHERE name = 'Azeite de oliva extravirgem';

INSERT INTO foods (
    name, category, market_section,
    kcal_per_100g, protein_per_100g, carbs_per_100g, fat_per_100g, fiber_per_100g,
    unit_label, unit_grams, default_price_brl, restriction_tags, taco_code
) VALUES
('Coxa de frango sem pele', 'PROTEINA', 'ACOUGUE_OVOS', 119.95, 17.81, 0.02, 4.86, 0.00, '1 kg', 1000, 13.90, 'carne', 399),
('Asa de frango', 'PROTEINA', 'ACOUGUE_OVOS', 213.19, 18.10, 0.00, 15.07, 0.00, '1 kg', 1000, 14.50, 'carne', 391),
('Coração de frango', 'PROTEINA', 'ACOUGUE_OVOS', 221.50, 12.58, 0.00, 18.60, 0.00, 'bandeja 1 kg', 1000, 26.90, 'carne', 394),
('Fígado de frango', 'PROTEINA', 'ACOUGUE_OVOS', 106.48, 17.59, 0.00, 3.49, 0.00, 'bandeja 1 kg', 1000, 9.90, 'carne', 400),
('Patinho bovino magro', 'PROTEINA', 'ACOUGUE_OVOS', 133.47, 21.72, 0.00, 4.51, 0.00, '1 kg', 1000, 39.90, 'carne', 376),
('Músculo bovino sem gordura', 'PROTEINA', 'ACOUGUE_OVOS', 141.58, 21.56, 0.00, 5.49, 0.00, '1 kg', 1000, 29.90, 'carne', 372),
('Coxão duro bovino', 'PROTEINA', 'ACOUGUE_OVOS', 147.97, 21.51, 0.00, 6.22, 0.00, '1 kg', 1000, 34.90, 'carne', 350),
('Coxão mole bovino', 'PROTEINA', 'ACOUGUE_OVOS', 169.07, 21.23, 0.00, 8.69, 0.00, '1 kg', 1000, 38.90, 'carne', 352),
('Paleta bovina magra', 'PROTEINA', 'ACOUGUE_OVOS', 140.94, 21.03, 0.00, 5.67, 0.00, '1 kg', 1000, 31.90, 'carne', 375),
('Fígado bovino', 'PROTEINA', 'ACOUGUE_OVOS', 141.05, 20.71, 1.11, 5.36, 0.00, '1 kg', 1000, 18.90, 'carne', 355),
('Bisteca suína', 'PROTEINA', 'ACOUGUE_OVOS', 164.12, 21.50, 0.00, 8.02, 0.00, '1 kg', 1000, 19.90, 'carne', 427),
('Pernil suíno', 'PROTEINA', 'ACOUGUE_OVOS', 186.06, 20.13, 0.00, 11.10, 0.00, '1 kg', 1000, 18.90, 'carne', 436),
('Ovo de codorna', 'PROTEINA', 'ACOUGUE_OVOS', 176.89, 13.69, 0.77, 12.68, 0.00, 'bandeja 30 un.', 300, 9.90, 'ovo', 485),
('Atum ralado em conserva', 'PROTEINA', 'MERCEARIA', 165.91, 26.19, 0.00, 6.00, 0.00, 'lata 170g', 170, 7.90, 'peixe', 277),
('Filé de merluza congelado', 'PROTEINA', 'ACOUGUE_OVOS', 89.13, 16.61, 0.00, 2.02, 0.00, 'pacote 800g', 800, 26.90, 'peixe', 302),
('Filé de pescada', 'PROTEINA', 'ACOUGUE_OVOS', 107.21, 16.65, 0.00, 4.00, 0.00, 'pacote 800g', 800, 28.90, 'peixe', 307),
('Posta de cação', 'PROTEINA', 'ACOUGUE_OVOS', 83.33, 17.85, 0.00, 0.79, 0.00, 'pacote 800g', 800, 27.90, 'peixe', 283),
('Sardinha fresca inteira', 'PROTEINA', 'ACOUGUE_OVOS', 113.90, 21.08, 0.00, 2.65, 0.00, '1 kg', 1000, 15.90, 'peixe', 321),
('Iogurte natural integral', 'PROTEINA', 'LATICINIOS', 51.49, 4.06, 1.92, 3.04, 0.00, 'pote 170g', 170, 3.79, 'lactose,leite', 448),
('Iogurte natural desnatado', 'PROTEINA', 'LATICINIOS', 41.49, 3.83, 5.77, 0.32, 0.00, 'pote 170g', 170, 3.99, 'lactose,leite', 449),
('Leite em pó desnatado', 'PROTEINA', 'LATICINIOS', 361.61, 34.69, 53.04, 0.93, 0.00, 'pacote 400g', 400, 16.90, 'lactose,leite', 456),
('Queijo minas frescal', 'PROTEINA', 'LATICINIOS', 264.27, 17.41, 3.24, 20.18, 0.00, 'peça 500g', 500, 19.90, 'lactose,leite', 461),
('Queijo ricota fresca', 'PROTEINA', 'LATICINIOS', 139.73, 12.60, 3.79, 8.11, 0.00, 'peça 400g', 400, 13.90, 'lactose,leite', 469),
('Queijo muçarela fatiado', 'PROTEINA', 'LATICINIOS', 329.87, 22.65, 3.05, 25.18, 0.00, 'bandeja 300g', 300, 15.90, 'lactose,leite', 463),
('Tofu (queijo de soja)', 'PROTEINA', 'LATICINIOS', 64.49, 6.55, 2.13, 3.95, 0.75, 'bloco 500g', 500, 14.90, '', 584),
('Feijão preto cru', 'LEGUMINOSA', 'MERCEARIA', 323.57, 21.34, 58.75, 1.24, 21.83, 'pacote 1 kg', 1000, 7.99, '', 568),
('Feijão fradinho cru', 'LEGUMINOSA', 'MERCEARIA', 339.16, 20.21, 61.24, 2.37, 23.59, 'pacote 500g', 500, 6.99, '', 564),
('Feijão jalo cru', 'LEGUMINOSA', 'MERCEARIA', 327.91, 20.10, 61.48, 0.95, 30.32, 'pacote 500g', 500, 8.49, '', 566),
('Feijão rosinha cru', 'LEGUMINOSA', 'MERCEARIA', 336.96, 20.92, 62.22, 1.33, 20.63, 'pacote 500g', 500, 7.99, '', 572),
('Feijão roxo cru', 'LEGUMINOSA', 'MERCEARIA', 331.41, 22.17, 59.99, 1.24, 33.84, 'pacote 500g', 500, 8.49, '', 574),
('Grão-de-bico cru', 'LEGUMINOSA', 'MERCEARIA', 354.70, 21.23, 57.88, 5.43, 12.36, 'pacote 500g', 500, 9.90, '', 575),
('Ervilha em conserva drenada', 'LEGUMINOSA', 'MERCEARIA', 73.84, 4.60, 13.44, 0.38, 5.08, 'lata 170g', 170, 4.29, '', 560),
('Farinha de soja', 'LEGUMINOSA', 'MERCEARIA', 403.96, 36.03, 38.44, 14.63, 20.18, 'pacote 500g', 500, 8.90, '', 581),
('Arroz integral cru', 'CARBOIDRATO', 'MERCEARIA', 359.68, 7.32, 77.45, 1.86, 4.82, 'pacote 1 kg', 1000, 7.99, '', 2),
('Arroz branco tipo 2 cru', 'CARBOIDRATO', 'MERCEARIA', 358.12, 7.24, 78.88, 0.28, 1.72, 'pacote 1 kg', 1000, 5.79, '', 6),
('Canjica branca crua', 'CARBOIDRATO', 'MERCEARIA', 357.60, 7.20, 78.06, 0.97, 5.50, 'pacote 500g', 500, 5.49, '', 19),
('Farinha de arroz', 'CARBOIDRATO', 'MERCEARIA', 363.06, 1.27, 85.50, 0.30, 0.58, 'pacote 500g', 500, 6.99, '', 31),
('Fubá de milho cru', 'CARBOIDRATO', 'MERCEARIA', 353.48, 7.21, 78.87, 1.90, 4.71, 'pacote 500g', 500, 3.49, '', 43),
('Amido de milho', 'CARBOIDRATO', 'MERCEARIA', 361.37, 0.60, 87.15, 0.00, 0.74, 'caixa 500g', 500, 6.49, '', 42),
('Farinha de mandioca crua', 'CARBOIDRATO', 'MERCEARIA', 360.87, 1.55, 87.90, 0.28, 6.39, 'pacote 500g', 500, 4.99, '', 121),
('Goma de tapioca (fécula)', 'CARBOIDRATO', 'MERCEARIA', 330.85, 0.52, 81.15, 0.28, 0.65, 'pacote 500g', 500, 6.99, '', 124),
('Pão de forma integral', 'CARBOIDRATO', 'MERCEARIA', 253.19, 9.43, 49.94, 3.65, 6.88, 'pacote 450g', 450, 8.99, 'gluten', 52),
('Pão de forma de aveia', 'CARBOIDRATO', 'MERCEARIA', 343.09, 12.35, 59.57, 5.69, 5.98, 'pacote 450g', 450, 9.49, 'gluten', 48),
('Batata inglesa', 'CARBOIDRATO', 'HORTIFRUTI', 64.37, 1.77, 14.69, 0.00, 1.16, '1 kg', 1000, 5.99, '', 92),
('Batata baroa (mandioquinha)', 'CARBOIDRATO', 'HORTIFRUTI', 100.98, 1.05, 23.98, 0.17, 2.06, '1 kg', 1000, 9.99, '', 87),
('Mandioca (aipim) crua', 'CARBOIDRATO', 'HORTIFRUTI', 151.42, 1.13, 36.17, 0.30, 1.88, '1 kg', 1000, 5.49, '', 130),
('Inhame cru', 'CARBOIDRATO', 'HORTIFRUTI', 96.70, 2.05, 23.23, 0.21, 1.65, '1 kg', 1000, 6.99, '', 126),
('Cará cru', 'CARBOIDRATO', 'HORTIFRUTI', 95.63, 2.28, 22.95, 0.14, 7.27, '1 kg', 1000, 6.49, '', 103),
('Milho verde em espiga', 'CARBOIDRATO', 'HORTIFRUTI', 138.17, 6.59, 28.56, 0.61, 3.92, 'bandeja 500g', 500, 5.99, '', 44),
('Abóbora cabotiá', 'VEGETAL', 'HORTIFRUTI', 38.60, 1.75, 8.36, 0.54, 2.17, '1 kg', 1000, 4.99, '', 65),
('Abobrinha italiana', 'VEGETAL', 'HORTIFRUTI', 19.28, 1.14, 4.29, 0.14, 1.35, '1 kg', 1000, 5.49, '', 71),
('Alface crespa', 'VEGETAL', 'HORTIFRUTI', 10.68, 1.35, 1.70, 0.16, 1.83, 'pé ~250g', 250, 3.49, '', 78),
('Alface americana', 'VEGETAL', 'HORTIFRUTI', 8.79, 0.61, 1.75, 0.13, 1.02, 'pé ~300g', 300, 4.49, '', 77),
('Agrião', 'VEGETAL', 'HORTIFRUTI', 16.58, 2.69, 2.25, 0.24, 2.14, 'maço 200g', 200, 3.99, '', 75),
('Rúcula', 'VEGETAL', 'HORTIFRUTI', 13.13, 1.77, 2.22, 0.11, 1.74, 'maço 200g', 200, 3.99, '', 152),
('Couve manteiga', 'VEGETAL', 'HORTIFRUTI', 27.06, 2.87, 4.33, 0.55, 3.12, 'maço 250g', 250, 3.49, '', 115),
('Espinafre', 'VEGETAL', 'HORTIFRUTI', 16.10, 2.00, 2.57, 0.24, 2.10, 'maço 250g', 250, 4.49, '', 119),
('Brócolis comum', 'VEGETAL', 'HORTIFRUTI', 25.50, 3.64, 4.03, 0.27, 2.88, 'unidade 400g', 400, 6.99, '', 101),
('Couve-flor', 'VEGETAL', 'HORTIFRUTI', 22.56, 1.91, 4.52, 0.21, 2.35, 'unidade 500g', 500, 7.49, '', 117),
('Beterraba', 'VEGETAL', 'HORTIFRUTI', 48.83, 1.95, 11.11, 0.09, 3.37, '1 kg', 1000, 4.99, '', 98),
('Chuchu', 'VEGETAL', 'HORTIFRUTI', 16.98, 0.70, 4.14, 0.06, 1.28, '1 kg', 1000, 3.99, '', 113),
('Pepino comum', 'VEGETAL', 'HORTIFRUTI', 9.53, 0.87, 2.04, 0.00, 1.12, '1 kg', 1000, 4.99, '', 142),
('Berinjela', 'VEGETAL', 'HORTIFRUTI', 19.63, 1.22, 4.43, 0.10, 2.87, '1 kg', 1000, 5.99, '', 96),
('Quiabo', 'VEGETAL', 'HORTIFRUTI', 29.94, 1.92, 6.37, 0.30, 4.55, 'bandeja 400g', 400, 5.49, '', 147),
('Vagem', 'VEGETAL', 'HORTIFRUTI', 24.90, 1.79, 5.35, 0.17, 2.38, 'bandeja 400g', 400, 5.99, '', 162),
('Cebola branca', 'VEGETAL', 'HORTIFRUTI', 39.42, 1.71, 8.85, 0.08, 2.19, '1 kg', 1000, 5.99, '', 107),
('Alho nacional', 'VEGETAL', 'HORTIFRUTI', 113.13, 7.01, 23.91, 0.22, 4.32, 'rede 200g', 200, 6.99, '', 82),
('Pimentão verde', 'VEGETAL', 'HORTIFRUTI', 21.29, 1.05, 4.89, 0.15, 2.56, '1 kg', 1000, 6.49, '', 144),
('Repolho roxo', 'VEGETAL', 'HORTIFRUTI', 30.91, 1.91, 7.20, 0.06, 1.97, 'unidade ~1 kg', 1000, 5.49, '', 150),
('Banana nanica', 'FRUTA', 'HORTIFRUTI', 91.53, 1.40, 23.85, 0.12, 1.95, '1 kg', 1000, 5.49, '', 179),
('Banana-da-terra', 'FRUTA', 'HORTIFRUTI', 128.02, 1.43, 33.67, 0.24, 1.53, '1 kg', 1000, 8.99, '', 175),
('Laranja pera', 'FRUTA', 'HORTIFRUTI', 36.77, 1.04, 8.95, 0.13, 0.77, '1 kg', 1000, 4.99, '', 214),
('Tangerina poncã', 'FRUTA', 'HORTIFRUTI', 37.83, 0.85, 9.61, 0.07, 0.94, '1 kg', 1000, 5.99, '', 251),
('Limão tahiti', 'FRUTA', 'HORTIFRUTI', 31.82, 0.94, 11.08, 0.14, 1.18, '1 kg', 1000, 4.99, '', 220),
('Mamão formosa', 'FRUTA', 'HORTIFRUTI', 45.34, 0.82, 11.55, 0.12, 1.81, '1 kg', 1000, 6.49, '', 225),
('Manga tommy', 'FRUTA', 'HORTIFRUTI', 50.69, 0.86, 12.77, 0.22, 2.07, '1 kg', 1000, 5.99, '', 231),
('Abacaxi pérola', 'FRUTA', 'HORTIFRUTI', 48.32, 0.86, 12.33, 0.12, 0.99, 'unidade ~1,2 kg', 1200, 7.99, '', 164),
('Melancia', 'FRUTA', 'HORTIFRUTI', 32.61, 0.88, 8.14, 0.00, 0.12, 'fatia 1,5 kg', 1500, 5.99, '', 235),
('Melão amarelo', 'FRUTA', 'HORTIFRUTI', 29.37, 0.68, 7.53, 0.00, 0.25, '1 kg', 1000, 6.49, '', 236),
('Goiaba vermelha', 'FRUTA', 'HORTIFRUTI', 54.17, 1.09, 13.01, 0.44, 6.22, '1 kg', 1000, 6.99, '', 200),
('Morango fresco', 'FRUTA', 'HORTIFRUTI', 30.15, 0.89, 6.82, 0.31, 1.72, 'bandeja 250g', 250, 7.99, '', 239),
('Pera williams', 'FRUTA', 'HORTIFRUTI', 53.31, 0.57, 14.02, 0.11, 3.01, '1 kg', 1000, 10.90, '', 243),
('Uva rubi', 'FRUTA', 'HORTIFRUTI', 49.06, 0.61, 12.70, 0.16, 0.93, 'bandeja 500g', 500, 7.99, '', 257),
('Abacate', 'GORDURA_BOA', 'HORTIFRUTI', 96.15, 1.24, 6.03, 8.40, 6.31, '1 kg', 1000, 7.99, '', 163),
('Amendoim em grão cru', 'GORDURA_BOA', 'MERCEARIA', 544.05, 27.19, 20.31, 43.85, 8.04, 'pacote 500g', 500, 7.99, 'amendoim', 557),
('Semente de linhaça', 'GORDURA_BOA', 'MERCEARIA', 495.10, 14.08, 43.31, 32.25, 33.50, 'pacote 200g', 200, 4.99, '', 594),
('Semente de gergelim', 'GORDURA_BOA', 'MERCEARIA', 583.55, 21.16, 21.62, 50.43, 11.87, 'pacote 200g', 200, 6.99, '', 593),
('Castanha-de-caju torrada', 'GORDURA_BOA', 'MERCEARIA', 570.17, 18.51, 29.13, 46.28, 3.66, 'pacote 150g', 150, 14.90, '', 588),
('Castanha-do-pará (Brasil)', 'GORDURA_BOA', 'MERCEARIA', 642.96, 14.54, 15.08, 63.46, 7.93, 'pacote 150g', 150, 15.90, '', 589),
('Coco seco (polpa)', 'GORDURA_BOA', 'MERCEARIA', 406.49, 3.69, 10.40, 41.98, 5.38, 'pacote 200g', 200, 6.49, '', 590),
('Manteiga sem sal', 'GORDURA_BOA', 'LATICINIOS', 757.54, 0.40, 0.00, 86.04, 0.00, 'tablete 200g', 200, 11.90, 'lactose,leite', 262);
