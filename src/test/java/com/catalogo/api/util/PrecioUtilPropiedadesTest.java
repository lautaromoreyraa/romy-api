package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.catalogo.api.fixture.DatosAleatorios;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class PrecioUtilPropiedadesTest {

    private static Stream<BigDecimal> precios() {
        return DatosAleatorios.importes("0", "999999999.99");
    }

    private static String formatear(BigDecimal precio, char miles, char decimal) {
        DecimalFormatSymbols simbolos = new DecimalFormatSymbols(Locale.ROOT);
        simbolos.setGroupingSeparator(miles);
        simbolos.setDecimalSeparator(decimal);
        DecimalFormat formato = new DecimalFormat("#,##0.00", simbolos);
        formato.setGroupingUsed(true);
        return formato.format(precio);
    }

    private static void devuelveElMismoPrecio(String texto, BigDecimal precio) {
        Optional<BigDecimal> interpretado = PrecioUtil.interpretar(texto);

        assertThat(interpretado).as("interpretar(\"%s\")", texto).contains(precio.setScale(2));
    }

    @ParameterizedTest
    @MethodSource("precios")
    void unPrecioEscritoComoEnArgentinaConPesosYMilesSeInterpretaIgual(BigDecimal precio) {
        devuelveElMismoPrecio("$ " + formatear(precio, '.', ','), precio);
    }

    @ParameterizedTest
    @MethodSource("precios")
    void unPrecioEscritoComoEnEstadosUnidosConMilesSeInterpretaIgual(BigDecimal precio) {
        devuelveElMismoPrecio(formatear(precio, ',', '.'), precio);
    }

    @ParameterizedTest
    @MethodSource("precios")
    void elResultadoSiempreTieneEscalaDos(BigDecimal precio) {
        Optional<BigDecimal> interpretado = PrecioUtil.interpretar("$ " + formatear(precio, '.', ','));

        assertThat(interpretado).isPresent();
        assertThat(interpretado.get().scale()).isEqualTo(2);
    }
}
