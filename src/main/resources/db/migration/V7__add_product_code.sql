ALTER TABLE product ADD COLUMN code VARCHAR(50) NULL AFTER id;
CREATE UNIQUE INDEX uk_product_code ON product (code);
