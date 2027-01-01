package com.catalogo.api.fixture;

import java.math.BigDecimal;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class DatosAleatorios {

    public static final int CASOS = 1000;

    private DatosAleatorios() {
    }

    public static Stream<BigDecimal> importes(String minimo, String maximo) {
        BigDecimal desde = new BigDecimal(minimo).setScale(2);
        BigDecimal hasta = new BigDecimal(maximo).setScale(2);
        return Stream.concat(Stream.of(desde, hasta), Stream.generate(() -> importe(desde, hasta)).limit(CASOS));
    }

    private static BigDecimal importe(BigDecimal desde, BigDecimal hasta) {
        return BigDecimal.valueOf(
                ThreadLocalRandom.current()
                        .nextLong(desde.unscaledValue().longValueExact(), hasta.unscaledValue().longValueExact() + 1),
                2);
    }

    public static String texto(String letras, int minimo, int maximo) {
        return ThreadLocalRandom.current()
                .ints(ThreadLocalRandom.current().nextInt(minimo, maximo + 1), 0, letras.length())
                .mapToObj(posicion -> String.valueOf(letras.charAt(posicion)))
                .collect(Collectors.joining());
    }
}
