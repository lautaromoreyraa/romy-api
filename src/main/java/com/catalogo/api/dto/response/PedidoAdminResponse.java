package com.catalogo.api.dto.response;

import com.catalogo.api.enumeration.EstadoDePedido;
import com.catalogo.api.enumeration.FormaDeEntrega;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record PedidoAdminResponse(
        Long numero,
        String idPublico,
        EstadoDePedido estado,
        String nombreDelCliente,
        String telefono,
        FormaDeEntrega formaDeEntrega,
        String direccion,
        BigDecimal latitud,
        BigDecimal longitud,
        String nota,
        List<LineaDePedidoResponse> lineas,
        BigDecimal costoDeEnvio,
        BigDecimal total,
        String linkDePago,
        Instant creadoEn,
        Instant confirmadoEn,
        Instant venceEn,
        Instant pagadoEn,
        Instant entregadoEn,
        Instant rechazadoEn) {
}
