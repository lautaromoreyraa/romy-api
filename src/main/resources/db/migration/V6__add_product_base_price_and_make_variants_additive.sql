-- Pricing model pivot: price used to live only on product_variant (every
-- product required at least one variant, and that variant's price WAS the
-- product's sellable price). Now product has its own base price, and
-- variants become optional, additive add-ons (e.g. toppings) whose price
-- is summed on top of the base price when selected -- never a replacement
-- for it.
ALTER TABLE product
    ADD COLUMN price DECIMAL(10, 2) NOT NULL DEFAULT 0 COMMENT 'Base price. Sellable total = price + each selected/active variant price (additive).';

-- Backfill: a product that had EXACTLY one variant was, under the old
-- model, using that variant purely to carry "the" price (Tano's pizzas:
-- one variant named "Unica"). Promote that price to the new base price
-- column and drop the now-redundant variant -- zero variants is a normal,
-- valid state under the new model.
--
-- Products with zero or multiple variants are left with a 0 base price and
-- their variants untouched: there's no principled way to auto-split a
-- multi-variant "choose one size" product (the seeded [TEST] product) into
-- "base + add-ons" without a human decision, so this is intentionally left
-- for the admin to review rather than guessed at here.
UPDATE product p
    JOIN (
        SELECT product_id, MIN(price) AS only_price
        FROM product_variant
        GROUP BY product_id
        HAVING COUNT(*) = 1
    ) v ON v.product_id = p.id
    SET p.price = v.only_price;

DELETE pv FROM product_variant pv
    JOIN (
        SELECT product_id, MIN(id) AS only_variant_id
        FROM product_variant
        GROUP BY product_id
        HAVING COUNT(*) = 1
    ) v ON v.product_id = pv.product_id AND pv.id = v.only_variant_id;

ALTER TABLE product
    ALTER COLUMN price DROP DEFAULT;
