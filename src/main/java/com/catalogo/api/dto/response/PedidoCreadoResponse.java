package com.catalogo.api.dto.response;

import java.math.BigDecimal;

public record PedidoCreadoResponse(Long numero, String idPublico, BigDecimal total) {
}
