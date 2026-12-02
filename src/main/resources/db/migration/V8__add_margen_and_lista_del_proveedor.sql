ALTER TABLE business_config ADD COLUMN margen_porcentaje DECIMAL(5, 2) NOT NULL DEFAULT 0;

CREATE TABLE articulo_de_proveedor (
    codigo          VARCHAR(20)    NOT NULL,
    descripcion     VARCHAR(255)   NOT NULL,
    ean             VARCHAR(30)    NULL,
    precio_con_iva  DECIMAL(12, 2) NOT NULL,
    PRIMARY KEY (codigo),
    INDEX ix_articulo_de_proveedor_ean (ean)
);
