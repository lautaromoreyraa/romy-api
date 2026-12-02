package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PrecioPublicoUtilTest {

    private static BigDecimal calcular(String precioConIva, String margen) {
        return PrecioPublicoUtil.calcular(new BigDecimal(precioConIva), new BigDecimal(margen));
    }

    @Test
    void sumaElMargenYRedondeaAlPesoEnteroMasCercano() {
        assertThat(calcular("25155.90", "40")).isEqualTo(new BigDecimal("35218.00"));
    }

    @Test
    void devuelveElPrecioConEscalaDos() {
        assertThat(calcular("24943.45", "35").scale()).isEqualTo(2);
        assertThat(calcular("100", "0").scale()).isEqualTo(2);
    }

    @Test
    void conMargenCeroDejaElPrecioConIvaRedondeadoAlPeso() {
        assertThat(calcular("24943.45", "0")).isEqualTo(new BigDecimal("24943.00"));
    }

    @ParameterizedTest
    @CsvSource({
            "100.50, 0, 101.00",
            "100.49, 0, 100.00",
            "1000.00, 0.05, 1001.00",
            "999.99, 0, 1000.00"
    })
    void elMedioPesoRedondeaHaciaArriba(String precioConIva, String margen, String esperado) {
        assertThat(calcular(precioConIva, margen)).isEqualTo(new BigDecimal(esperado));
    }

    @Test
    void aceptaUnMargenConDecimales() {
        assertThat(calcular("1000.00", "12.5")).isEqualTo(new BigDecimal("1125.00"));
    }

    @Test
    void conElMargenMaximoDeQuinientosMultiplicaPorSeis() {
        assertThat(calcular("1000.00", "500")).isEqualTo(new BigDecimal("6000.00"));
    }
}
