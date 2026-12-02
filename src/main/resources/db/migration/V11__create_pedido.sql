CREATE TABLE pedido (
    numero BIGINT NOT NULL AUTO_INCREMENT,
    id_publico CHAR(36) NOT NULL,
    nombre_del_cliente VARCHAR(60) NOT NULL,
    telefono VARCHAR(20) NOT NULL,
    forma_de_entrega VARCHAR(10) NOT NULL,
    direccion VARCHAR(200) NULL,
    nota VARCHAR(500) NULL,
    estado VARCHAR(12) NOT NULL,
    costo_de_envio DECIMAL(10, 2) NOT NULL DEFAULT 0,
    total DECIMAL(12, 2) NOT NULL,
    link_de_pago VARCHAR(500) NULL,
    preferencia_id VARCHAR(100) NULL,
    creado_en DATETIME(6) NOT NULL,
    confirmado_en DATETIME(6) NULL,
    vence_en DATETIME(6) NULL,
    pagado_en DATETIME(6) NULL,
    entregado_en DATETIME(6) NULL,
    rechazado_en DATETIME(6) NULL,
    actualizado_en DATETIME(6) NOT NULL,
    PRIMARY KEY (numero),
    CONSTRAINT uk_pedido_id_publico UNIQUE (id_publico),
    INDEX idx_pedido_estado (estado)
);

CREATE TABLE linea_de_pedido (
    id BIGINT NOT NULL AUTO_INCREMENT,
    pedido_numero BIGINT NOT NULL,
    producto_id BIGINT NOT NULL,
    codigo VARCHAR(50) NULL,
    nombre VARCHAR(400) NOT NULL,
    precio_unitario DECIMAL(10, 2) NOT NULL,
    cantidad INT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_linea_de_pedido_pedido FOREIGN KEY (pedido_numero) REFERENCES pedido (numero) ON DELETE CASCADE
);

CREATE TABLE pago_de_mercado_pago (
    id BIGINT NOT NULL AUTO_INCREMENT,
    pago_id VARCHAR(40) NOT NULL,
    pedido_numero BIGINT NULL,
    monto DECIMAL(12, 2) NOT NULL,
    moneda VARCHAR(3) NOT NULL,
    coincide BOOLEAN NOT NULL,
    recibido_en DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_pago_de_mercado_pago_pago_id UNIQUE (pago_id)
);
