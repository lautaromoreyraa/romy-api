ALTER TABLE pedido
    ADD COLUMN latitud DECIMAL(9,6) NULL AFTER direccion,
    ADD COLUMN longitud DECIMAL(9,6) NULL AFTER latitud;
