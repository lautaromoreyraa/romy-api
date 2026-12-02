package com.catalogo.api.dto.response;

import com.catalogo.api.enumeration.EstadoDePedido;
import com.catalogo.api.enumeration.FormaDeEntrega;
import java.math.BigDecimal;
import java.time.Instant;

public record PedidoResumenResponse(
        Long numero,
        EstadoDePedido estado,
        String nombreDelCliente,
        FormaDeEntrega formaDeEntrega,
        BigDecimal total,
        Instant creadoEn) {
}
