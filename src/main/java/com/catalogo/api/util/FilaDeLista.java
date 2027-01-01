package com.catalogo.api.util;

import java.math.BigDecimal;

public record FilaDeLista(String codigo, String descripcion, String ean, BigDecimal precioConIva, int numeroDeFila) {
}
