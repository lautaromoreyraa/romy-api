package com.catalogo.api.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class PrecioPublicoUtil {

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    private PrecioPublicoUtil() {
    }

    public static BigDecimal calcular(BigDecimal precioConIva, BigDecimal margenPorcentaje) {
        BigDecimal margen = margenPorcentaje == null ? BigDecimal.ZERO : margenPorcentaje;
        BigDecimal factor = BigDecimal.ONE.add(margen.divide(CIEN));
        return precioConIva.multiply(factor).setScale(0, RoundingMode.HALF_UP).setScale(2);
    }
}
