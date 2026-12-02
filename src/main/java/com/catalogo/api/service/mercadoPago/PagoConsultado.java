package com.catalogo.api.service.mercadoPago;

import java.math.BigDecimal;

public record PagoConsultado(String id, String estado, String moneda, BigDecimal monto, String referenciaExterna) {
}
