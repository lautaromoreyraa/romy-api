package com.catalogo.api.dto.response;

import java.math.BigDecimal;

public record LineaDePedidoPublicaResponse(
        Long id,
        Long productoId,
        String nombre,
        BigDecimal precioUnitario,
        int cantidad,
        BigDecimal subtotal) {
}
