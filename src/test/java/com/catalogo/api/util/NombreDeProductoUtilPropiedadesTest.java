package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.catalogo.api.fixture.DatosAleatorios;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class NombreDeProductoUtilPropiedadesTest {

    private static final String MAYUSCULAS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final List<String> HABITUALES =
            List.of("X", "DE", "C/LUZ", "P/430", "473ML", "63X88X100HJ", "LAPIZ", "CUADER.C/E", "T/D", "Nº5");

    private static String palabra() {
        ThreadLocalRandom azar = ThreadLocalRandom.current();
        return switch (azar.nextInt(3)) {
            case 0 -> DatosAleatorios.texto(MAYUSCULAS + "ÑÁÉ", 1, 10);
            case 1 -> DatosAleatorios.texto(MAYUSCULAS + "0123456789/.-\"", 1, 8);
            default -> HABITUALES.get(azar.nextInt(HABITUALES.size()));
        };
    }

    private static String descripcion() {
        return Stream.generate(NombreDeProductoUtilPropiedadesTest::palabra)
                .limit(ThreadLocalRandom.current().nextInt(1, 11))
                .collect(Collectors.joining(" "));
    }

    private static Stream<String> descripcionesDelProveedor() {
        return Stream.concat(
                HABITUALES.stream(),
                Stream.generate(NombreDeProductoUtilPropiedadesTest::descripcion).limit(DatosAleatorios.CASOS));
    }

    private static Stream<String> nombresEscritosPorUnaPersona() {
        return Stream.concat(
                Stream.of(" ", "  a  b ", "a"),
                Stream.generate(() -> DatosAleatorios.texto("abcdefghijklmnopqrstuvwxyz ñá", 1, 40)).limit(DatosAleatorios.CASOS))
                .map(texto -> "Producto " + texto);
    }

    @ParameterizedTest
    @MethodSource("descripcionesDelProveedor")
    void armonizarDosVecesDaLoMismoQueUna(String descripcion) {
        String una = NombreDeProductoUtil.armonizar(descripcion);

        assertThat(NombreDeProductoUtil.armonizar(una)).isEqualTo(una);
    }

    @ParameterizedTest
    @MethodSource("descripcionesDelProveedor")
    void elNombreArmonizadoNoTieneEspaciosDeMas(String descripcion) {
        String armonizado = NombreDeProductoUtil.armonizar(descripcion);

        assertThat(armonizado).doesNotContain("  ").isEqualTo(armonizado.strip());
    }

    @ParameterizedTest
    @MethodSource("nombresEscritosPorUnaPersona")
    void unNombreEscritoPorUnaPersonaSoloPierdeLosEspaciosDeMas(String escrito) {
        assertThat(NombreDeProductoUtil.armonizar(escrito)).isEqualTo(escrito.strip().replaceAll("\\s+", " "));
    }
}
