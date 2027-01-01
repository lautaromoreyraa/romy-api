package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.catalogo.api.fixture.DatosAleatorios;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Iterator;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class PrecioPublicoUtilPropiedadesTest {

    private static final List<String> PRECIOS_EXTREMOS = List.of("0.01", "9999999999.99");
    private static final List<String> MARGENES_EXTREMOS = List.of("0.00", "500.00");

    private static Stream<BigDecimal> precios() {
        return DatosAleatorios.importes(PRECIOS_EXTREMOS.getFirst(), PRECIOS_EXTREMOS.getLast());
    }

    private static Stream<BigDecimal> margenes() {
        return DatosAleatorios.importes(MARGENES_EXTREMOS.getFirst(), MARGENES_EXTREMOS.getLast());
    }

    private static Stream<Arguments> preciosConMargen() {
        Iterator<BigDecimal> margenes = margenes().iterator();
        return Stream.concat(
                PRECIOS_EXTREMOS.stream()
                        .flatMap(precio -> MARGENES_EXTREMOS.stream().map(margen -> Arguments.of(precio, margen))),
                precios().map(precio -> Arguments.of(precio, margenes.next())));
    }

    private static Stream<Arguments> preciosConDosMargenes() {
        Iterator<BigDecimal> unos = margenes().iterator();
        Iterator<BigDecimal> otros = margenes().iterator();
        return Stream.concat(
                PRECIOS_EXTREMOS.stream()
                        .map(precio -> Arguments.of(precio, MARGENES_EXTREMOS.getFirst(), MARGENES_EXTREMOS.getLast())),
                precios().map(precio -> Arguments.of(precio, unos.next(), otros.next())));
    }

    @ParameterizedTest
    @MethodSource("precios")
    void conMargenCeroElPrecioPublicoEsElPrecioConIvaRedondeadoAlPeso(BigDecimal precio) {
        BigDecimal esperado = precio.setScale(0, RoundingMode.HALF_UP).setScale(2);

        assertThat(PrecioPublicoUtil.calcular(precio, BigDecimal.ZERO)).isEqualTo(esperado);
    }

    @ParameterizedTest
    @MethodSource("preciosConMargen")
    void elPrecioPublicoNuncaEsNegativo(BigDecimal precio, BigDecimal margen) {
        assertThat(PrecioPublicoUtil.calcular(precio, margen)).isGreaterThanOrEqualTo(BigDecimal.ZERO);
    }

    @ParameterizedTest
    @MethodSource("preciosConMargen")
    void elPrecioPublicoEsUnPesoEnteroConEscalaDos(
            BigDecimal precio, BigDecimal margen) {
        BigDecimal resultado = PrecioPublicoUtil.calcular(precio, margen);

        assertThat(resultado.scale()).isEqualTo(2);
        assertThat(resultado.remainder(BigDecimal.ONE)).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @ParameterizedTest
    @MethodSource("preciosConDosMargenes")
    void unMargenMayorNuncaDaUnPrecioMenor(
            BigDecimal precio,
            BigDecimal unMargen,
            BigDecimal otroMargen) {
        BigDecimal menor = unMargen.min(otroMargen);
        BigDecimal mayor = unMargen.max(otroMargen);

        assertThat(PrecioPublicoUtil.calcular(precio, mayor))
                .isGreaterThanOrEqualTo(PrecioPublicoUtil.calcular(precio, menor));
    }

    @ParameterizedTest
    @MethodSource("preciosConMargen")
    void elPrecioPublicoQuedaAMenosDeMedioPesoDelCalculoExacto(
            BigDecimal precio, BigDecimal margen) {
        BigDecimal exacto = precio.multiply(BigDecimal.ONE.add(margen.movePointLeft(2)));

        BigDecimal diferencia = PrecioPublicoUtil.calcular(precio, margen).subtract(exacto).abs();

        assertThat(diferencia).isLessThanOrEqualTo(new BigDecimal("0.5"));
    }
}
