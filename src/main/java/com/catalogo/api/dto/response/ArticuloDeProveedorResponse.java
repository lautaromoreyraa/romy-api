package com.catalogo.api.dto.response;

import java.math.BigDecimal;

public record ArticuloDeProveedorResponse(
        String codigo,
        String descripcion,
        String ean,
        BigDecimal precioConIva,
        BigDecimal precioPublico,
        boolean yaCargado) {
}
