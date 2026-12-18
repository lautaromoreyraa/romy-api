package com.catalogo.api.dto.response;

import com.catalogo.api.enumeration.EstadoDePedido;
import com.catalogo.api.enumeration.FormaDeEntrega;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record PedidoPublicoResponse(
        Long numero,
        EstadoDePedido estado,
        FormaDeEntrega formaDeEntrega,
        List<LineaDePedidoPublicaResponse> lineas,
        BigDecimal costoDeEnvio,
        BigDecimal total,
        String linkDePago,
        Instant venceEn) {
}
