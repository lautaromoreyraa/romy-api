package com.catalogo.api.dto.response;

import java.math.BigDecimal;

public record LineaDePedidoResponse(
        Long id,
        Long productoId,
        String codigo,
        String nombre,
        BigDecimal precioUnitario,
        int cantidad,
        BigDecimal subtotal) {
}
