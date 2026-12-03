ALTER TABLE business_config
    ADD COLUMN localidad VARCHAR(100) NULL AFTER direccion,
    ADD COLUMN provincia VARCHAR(100) NULL AFTER localidad,
    ADD COLUMN horarios VARCHAR(300) NULL AFTER provincia,
    ADD COLUMN precios_actualizados_en TIMESTAMP(6) NULL AFTER horarios;

UPDATE business_config
SET precios_actualizados_en = (
    SELECT MAX(terminada_en) FROM importacion_de_lista WHERE estado = 'TERMINADA'
);
