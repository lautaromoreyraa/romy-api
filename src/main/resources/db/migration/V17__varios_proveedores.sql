CREATE TABLE proveedor (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(120) NOT NULL UNIQUE,
    url_de_planilla VARCHAR(500),
    url_de_fotos VARCHAR(500),
    creado_en DATETIME(6) NOT NULL,
    CHECK (url_de_planilla LIKE 'https://%'),
    CHECK (url_de_fotos LIKE 'https://%')
);

INSERT INTO proveedor (id, nombre, url_de_fotos, creado_en)
VALUES (1, 'Proveedor principal', 'https://efrenlopezonline.com.ar/Images/Productos/L/', UTC_TIMESTAMP(6));

ALTER TABLE articulo_de_proveedor
    DROP PRIMARY KEY,
    ADD COLUMN id BIGINT AUTO_INCREMENT PRIMARY KEY,
    ADD COLUMN proveedor_id BIGINT NOT NULL DEFAULT 1,
    ADD FOREIGN KEY (proveedor_id) REFERENCES proveedor(id),
    ADD UNIQUE (proveedor_id, codigo);

ALTER TABLE importacion_de_lista
    ADD COLUMN proveedor_id BIGINT NOT NULL DEFAULT 1,
    ADD FOREIGN KEY (proveedor_id) REFERENCES proveedor(id);

ALTER TABLE product
    DROP INDEX uk_product_code,
    ADD COLUMN proveedor_id BIGINT,
    ADD FOREIGN KEY (proveedor_id) REFERENCES proveedor(id),
    ADD UNIQUE (proveedor_id, code);

UPDATE product SET proveedor_id = 1, updated_at = updated_at;

ALTER TABLE product
    MODIFY COLUMN proveedor_id BIGINT NOT NULL DEFAULT 1;
