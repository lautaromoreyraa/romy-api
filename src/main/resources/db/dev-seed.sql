INSERT INTO business_config (name, logo_url, whatsapp_number, currency)
VALUES ('Librería Romy', NULL, '5493624632790', 'ARS');

INSERT INTO category (name, display_order, active) VALUES
    ('Útiles', 0, TRUE),
    ('Marcadores', 1, TRUE),
    ('Agendas', 2, TRUE),
    ('Artística', 3, TRUE),
    ('Bijouterie', 4, TRUE),
    ('Mercería', 5, TRUE);

INSERT INTO product (proveedor_id, code, category_id, name, description, image_url, price, active, display_order) VALUES
    (1, 'LAP-001', 1, 'Lapicera BIC Cristal azul', 'Trazo mediano.', NULL, 850.00, TRUE, 0),
    (1, 'LAP-002', 1, 'Lapiceras BIC Celebration x2', NULL, NULL, 3200.00, TRUE, 1),
    (1, 'CAR-001', 1, 'Cartuchera Mooving 2 pisos', 'Con cierre y compartimentos.', NULL, 18900.00, TRUE, 2),
    (1, 'CUA-001', 1, 'Cuaderno Rivadavia ABC 50 hojas', NULL, NULL, 4300.00, TRUE, 3),
    (1, 'BOT-001', 1, 'Botella deportiva 750 ml', NULL, NULL, 12500.00, TRUE, 4),
    (1, 'MAR-001', 2, 'Marcadores Maped Color''Peps x12', NULL, NULL, 9800.00, TRUE, 0),
    (1, 'MAR-002', 2, 'Marcadores Faber-Castell x12', NULL, NULL, 8500.00, TRUE, 1),
    (1, 'AGE-001', 3, 'Agenda 2026 semanal', 'Tapa símil cuero, varios colores.', NULL, 15900.00, TRUE, 0),
    (1, 'PLA-001', 4, 'Plastilina Kimeleka x10', NULL, NULL, 6200.00, TRUE, 0),
    (1, 'BIJ-001', 5, 'Aros de acero quirúrgico', NULL, NULL, 5500.00, TRUE, 0),
    (1, 'MER-001', 6, 'Hilo de coser x100 m', NULL, NULL, 1200.00, TRUE, 0);

INSERT INTO product_variant (product_id, name, price, active) VALUES
    (4, 'Tapa dura', 1200.00, TRUE);
