-- Données de référence initiales (CLAUDE.md §9), modifiables ensuite par l'admin (sauf régions).
-- Libellés en français seulement : aucune traduction éwé ou kabiyè inventée.

INSERT INTO regions (code, name_fr, sort_order) VALUES
    ('MARITIME', 'Maritime', 1),
    ('PLATEAUX', 'Plateaux', 2),
    ('CENTRALE', 'Centrale', 3),
    ('KARA', 'Kara', 4),
    ('SAVANES', 'Savanes', 5);

-- Facteur vers le kg seulement quand il est fiable par définition ; sinon NULL.
INSERT INTO units (code, name_fr, kg_factor, sort_order, active, created_at, updated_at, version) VALUES
    ('KG', 'Kilogramme', 1, 1, true, now(), now(), 0),
    ('TONNE', 'Tonne', 1000, 2, true, now(), now(), 0),
    ('BAG_50KG', 'Sac de 50 kg', 50, 3, true, now(), now(), 0),
    ('BAG_100KG', 'Sac de 100 kg', 100, 4, true, now(), now(), 0),
    ('BASIN', 'Bassine', NULL, 5, true, now(), now(), 0),
    ('HEAP', 'Tas', NULL, 6, true, now(), now(), 0),
    ('PIECE', 'Unité', NULL, 7, true, now(), now(), 0),
    ('LITRE', 'Litre', NULL, 8, true, now(), now(), 0);

INSERT INTO categories (id, code, name_fr, sort_order, active, created_at, updated_at, version) VALUES
    (uuidv7(), 'CEREALS', 'Céréales', 1, true, now(), now(), 0),
    (uuidv7(), 'LEGUMES_OILSEEDS', 'Légumineuses et oléagineux', 2, true, now(), now(), 0),
    (uuidv7(), 'ROOTS_TUBERS', 'Racines et tubercules', 3, true, now(), now(), 0),
    (uuidv7(), 'CASH_CROPS', 'Cultures de rente', 4, true, now(), now(), 0),
    (uuidv7(), 'FRUITS', 'Fruits', 5, true, now(), now(), 0),
    (uuidv7(), 'VEGETABLES', 'Légumes', 6, true, now(), now(), 0),
    (uuidv7(), 'PROCESSED', 'Produits transformés', 7, true, now(), now(), 0);

INSERT INTO products (id, category_id, code, name_fr, sort_order, active, created_at, updated_at, version)
SELECT uuidv7(), c.id, p.code, p.name_fr, p.sort_order, true, now(), now(), 0
FROM (VALUES
    ('CEREALS', 'MAIZE', 'Maïs', 1),
    ('CEREALS', 'SORGHUM', 'Sorgho', 2),
    ('CEREALS', 'MILLET', 'Mil', 3),
    ('CEREALS', 'RICE', 'Riz', 4),
    ('CEREALS', 'FONIO', 'Fonio', 5),
    ('LEGUMES_OILSEEDS', 'SOYBEAN', 'Soja', 1),
    ('LEGUMES_OILSEEDS', 'COWPEA', 'Niébé', 2),
    ('LEGUMES_OILSEEDS', 'GROUNDNUT', 'Arachide', 3),
    ('LEGUMES_OILSEEDS', 'SESAME', 'Sésame', 4),
    ('ROOTS_TUBERS', 'CASSAVA', 'Manioc', 1),
    ('ROOTS_TUBERS', 'YAM', 'Igname', 2),
    ('ROOTS_TUBERS', 'SWEET_POTATO', 'Patate douce', 3),
    ('ROOTS_TUBERS', 'TARO', 'Taro', 4),
    ('CASH_CROPS', 'COFFEE', 'Café', 1),
    ('CASH_CROPS', 'COCOA', 'Cacao', 2),
    ('CASH_CROPS', 'COTTON', 'Coton', 3),
    ('CASH_CROPS', 'CASHEW', 'Anacarde', 4),
    ('CASH_CROPS', 'SHEA', 'Karité', 5),
    ('FRUITS', 'PINEAPPLE', 'Ananas', 1),
    ('FRUITS', 'MANGO', 'Mangue', 2),
    ('FRUITS', 'BANANA', 'Banane', 3),
    ('FRUITS', 'CITRUS', 'Agrumes', 4),
    ('VEGETABLES', 'TOMATO', 'Tomate', 1),
    ('VEGETABLES', 'CHILI_PEPPER', 'Piment', 2),
    ('VEGETABLES', 'ONION', 'Oignon', 3),
    ('VEGETABLES', 'OKRA', 'Gombo', 4),
    ('VEGETABLES', 'LEAFY_VEGETABLES', 'Légumes feuilles', 5),
    ('PROCESSED', 'GARI', 'Gari', 1),
    ('PROCESSED', 'TAPIOCA', 'Tapioca', 2),
    ('PROCESSED', 'FLOURS', 'Farines', 3)
) AS p (category_code, code, name_fr, sort_order)
JOIN categories c ON c.code = p.category_code;
