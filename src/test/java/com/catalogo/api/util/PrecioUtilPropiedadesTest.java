package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Optional;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

class PrecioUtilPropiedadesTest {

    @Provide
    Arbitrary<BigDecimal> precios() {
        return Arbitraries.bigDecimals()
                .between(BigDecimal.ZERO, new BigDecimal("999999999.99"))
                .ofScale(2);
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

    @Property(tries = 1000)
    void unPrecioEscritoComoEnArgentinaConPesosYMilesSeInterpretaIgual(@ForAll("precios") BigDecimal precio) {
        devuelveElMismoPrecio("$ " + formatear(precio, '.', ','), precio);
    }

    @Property(tries = 1000)
    void unPrecioEscritoComoEnEstadosUnidosConMilesSeInterpretaIgual(@ForAll("precios") BigDecimal precio) {
        devuelveElMismoPrecio(formatear(precio, ',', '.'), precio);
    }

    @Property(tries = 1000)
    void elResultadoSiempreTieneEscalaDos(@ForAll("precios") BigDecimal precio) {
        Optional<BigDecimal> interpretado = PrecioUtil.interpretar("$ " + formatear(precio, '.', ','));

        assertThat(interpretado).isPresent();
        assertThat(interpretado.get().scale()).isEqualTo(2);
    }
}
