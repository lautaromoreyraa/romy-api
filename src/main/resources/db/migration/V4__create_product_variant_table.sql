-- Every product is expected to have at least one variant (enforced at the
-- application layer, not by the schema): price always lives here, never on
-- product. A mono-variant product (Tano's pizzas) and a multi-variant
-- product (a bookstore's paper sizes) use the exact same table.
CREATE TABLE product_variant
(
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    product_id  BIGINT        NOT NULL,
    name        VARCHAR(100)  NOT NULL,
    price       DECIMAL(10,2) NOT NULL,
    active      BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_variant_product FOREIGN KEY (product_id) REFERENCES product (id) ON DELETE CASCADE
);

CREATE INDEX idx_variant_product_id ON product_variant (product_id);
