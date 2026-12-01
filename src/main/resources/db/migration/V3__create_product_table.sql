CREATE TABLE product
(
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    category_id    BIGINT        NOT NULL,
    name           VARCHAR(150)  NOT NULL,
    description    VARCHAR(1000) NULL,
    image_url      VARCHAR(500)  NULL,
    active         BOOLEAN       NOT NULL DEFAULT TRUE,
    display_order  INT           NOT NULL DEFAULT 0,
    created_at     TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_product_category FOREIGN KEY (category_id) REFERENCES category (id)
);

CREATE INDEX idx_product_category_id ON product (category_id);
