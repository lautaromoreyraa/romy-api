-- Optional local-only seed data for Tano. NOT a Flyway migration on purpose:
-- seed/demo data must never ship as part of the schema history that runs in
-- every environment (including a fresh clone for a different business).
--
-- Usage (dev only):
--   docker exec -i catalogo-api-mysql mysql --default-character-set=utf8mb4 -ucatalogo -pcatalogo catalogo_dev < src/main/resources/db/dev-seed.sql
-- (--default-character-set=utf8mb4 matters: the mysql CLI defaults its
-- session to latin1 and will mangle accented characters otherwise, even
-- though the table itself is utf8mb4.)

INSERT INTO business_config (name, logo_url, whatsapp_number, currency)
VALUES ('Tano',
        'https://res.cloudinary.com/demo/image/upload/tano-logo.png',
        '5493624123456',
        'ARS');

INSERT INTO category (name, display_order, active) VALUES
    ('Pizzas', 0, TRUE),
    ('Bebidas', 1, TRUE);

-- Tano: price lives on the product itself now (base price). Variants, when
-- present, are optional additive add-ons (toppings/sauces) summed on top --
-- Fugazzeta/Napolitana/the drink have none, Muzzarella has two to exercise
-- that path with real data.
INSERT INTO product (category_id, name, description, image_url, price, active, display_order) VALUES
    (1, 'Muzzarella', 'Salsa de tomate, muzzarella y aceitunas.', 'https://res.cloudinary.com/demo/image/upload/pizza-muzzarella.jpg', 8000.00, TRUE, 0),
    (1, 'Fugazzeta', 'Muzzarella y cebolla caramelizada.', 'https://res.cloudinary.com/demo/image/upload/pizza-fugazzeta.jpg', 8500.00, TRUE, 1),
    (1, 'Napolitana', 'Muzzarella, tomate en rodajas, ajo y albahaca.', 'https://res.cloudinary.com/demo/image/upload/pizza-napolitana.jpg', 9000.00, TRUE, 2),
    (2, 'Gaseosa 1.5L', 'Línea Coca-Cola, a elección.', 'https://res.cloudinary.com/demo/image/upload/gaseosa.jpg', 2200.00, TRUE, 0);

INSERT INTO product_variant (product_id, name, price, active) VALUES
    (1, 'Extra queso', 800.00, TRUE),
    (1, 'Aceitunas', 500.00, TRUE);

-- Test-only product with several variants: under the OLD model this
-- represented "choose one size" (mutually exclusive). Under the additive
-- model that no longer maps cleanly (you wouldn't sum three paper sizes),
-- so this exists purely to exercise the multi-variant checkbox UI with
-- real data -- review/delete before shipping Tano's real catalog.
INSERT INTO category (name, display_order, active) VALUES
    ('[TEST] Multi-variante', 99, TRUE);
INSERT INTO product (category_id, name, description, image_url, price, active, display_order) VALUES
    (3, '[TEST] Cuaderno tapa dura', 'Producto de prueba para validar el selector de variantes (ahora aditivo).', NULL, 2100.00, TRUE, 0);
INSERT INTO product_variant (product_id, name, price, active) VALUES
    (5, 'Tapa reforzada', 400.00, TRUE),
    (5, 'Hojas rayadas premium', 300.00, TRUE),
    (5, 'Separadores', 250.00, TRUE);
