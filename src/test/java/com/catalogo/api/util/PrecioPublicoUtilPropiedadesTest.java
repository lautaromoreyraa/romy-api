package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.math.RoundingMode;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

class PrecioPublicoUtilPropiedadesTest {

    @Provide
    Arbitrary<BigDecimal> precios() {
        return Arbitraries.bigDecimals()
                .between(new BigDecimal("0.01"), new BigDecimal("9999999999.99"))
                .ofScale(2);
    }

    @Provide
    Arbitrary<BigDecimal> margenes() {
        return Arbitraries.bigDecimals()
                .between(BigDecimal.ZERO, new BigDecimal("500"))
                .ofScale(2);
    }

    @Property(tries = 1000)
    void conMargenCeroElPrecioPublicoEsElPrecioConIvaRedondeadoAlPeso(@ForAll("precios") BigDecimal precio) {
        BigDecimal esperado = precio.setScale(0, RoundingMode.HALF_UP).setScale(2);

        assertThat(PrecioPublicoUtil.calcular(precio, BigDecimal.ZERO)).isEqualTo(esperado);
    }

    @Property(tries = 1000)
    void elPrecioPublicoNuncaEsNegativo(@ForAll("precios") BigDecimal precio, @ForAll("margenes") BigDecimal margen) {
        assertThat(PrecioPublicoUtil.calcular(precio, margen)).isGreaterThanOrEqualTo(BigDecimal.ZERO);
    }

    @Property(tries = 1000)
    void elPrecioPublicoEsUnPesoEnteroConEscalaDos(
            @ForAll("precios") BigDecimal precio, @ForAll("margenes") BigDecimal margen) {
        BigDecimal resultado = PrecioPublicoUtil.calcular(precio, margen);

        assertThat(resultado.scale()).isEqualTo(2);
        assertThat(resultado.remainder(BigDecimal.ONE)).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Property(tries = 1000)
    void unMargenMayorNuncaDaUnPrecioMenor(
            @ForAll("precios") BigDecimal precio,
            @ForAll("margenes") BigDecimal unMargen,
            @ForAll("margenes") BigDecimal otroMargen) {
        BigDecimal menor = unMargen.min(otroMargen);
        BigDecimal mayor = unMargen.max(otroMargen);

        assertThat(PrecioPublicoUtil.calcular(precio, mayor))
                .isGreaterThanOrEqualTo(PrecioPublicoUtil.calcular(precio, menor));
    }

    @Property(tries = 1000)
    void elPrecioPublicoQuedaAMenosDeMedioPesoDelCalculoExacto(
            @ForAll("precios") BigDecimal precio, @ForAll("margenes") BigDecimal margen) {
        BigDecimal exacto = precio.multiply(BigDecimal.ONE.add(margen.movePointLeft(2)));

        BigDecimal diferencia = PrecioPublicoUtil.calcular(precio, margen).subtract(exacto).abs();

        assertThat(diferencia).isLessThanOrEqualTo(new BigDecimal("0.5"));
    }
}
