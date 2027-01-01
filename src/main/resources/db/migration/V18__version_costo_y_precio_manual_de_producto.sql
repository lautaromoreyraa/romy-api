ALTER TABLE product
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN costo DECIMAL(12, 2) NULL,
    ADD COLUMN precio_editado_a_mano BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE product p
JOIN articulo_de_proveedor a
    ON a.proveedor_id = p.proveedor_id
   AND a.codigo = p.code
SET p.costo = a.precio_con_iva,
    p.updated_at = p.updated_at
WHERE p.code IS NOT NULL;
