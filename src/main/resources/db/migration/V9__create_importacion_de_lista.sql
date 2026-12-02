CREATE TABLE importacion_de_lista (
    id                          BIGINT        NOT NULL AUTO_INCREMENT,
    estado                      VARCHAR(20)   NOT NULL,
    iniciada_en                 TIMESTAMP(6)  NOT NULL,
    terminada_en                TIMESTAMP(6)  NULL,
    articulos_en_lista          INT           NULL,
    precios_actualizados        INT           NULL,
    precios_sin_cambios         INT           NULL,
    productos_fuera_de_la_lista INT           NULL,
    filas_invalidas             VARCHAR(2000) NULL,
    error                       VARCHAR(500)  NULL,
    PRIMARY KEY (id),
    INDEX ix_importacion_de_lista_estado (estado)
);
