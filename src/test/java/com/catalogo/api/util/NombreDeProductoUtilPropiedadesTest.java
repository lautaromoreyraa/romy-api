package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

class NombreDeProductoUtilPropiedadesTest {

    @Provide
    Arbitrary<String> descripcionesDelProveedor() {
        Arbitrary<String> palabra = Arbitraries.oneOf(
                Arbitraries.strings().withCharRange('A', 'Z').withChars('Ñ', 'Á', 'É').ofMinLength(1).ofMaxLength(10),
                Arbitraries.strings().withCharRange('A', 'Z').withCharRange('0', '9').withChars('/', '.', '-', '"')
                        .ofMinLength(1).ofMaxLength(8),
                Arbitraries.of("X", "DE", "C/LUZ", "P/430", "473ML", "63X88X100HJ", "LAPIZ", "CUADER.C/E", "T/D", "Nº5"));
        return palabra.list().ofMinSize(1).ofMaxSize(10).map(palabras -> String.join(" ", palabras));
    }

    @Provide
    Arbitrary<String> nombresEscritosPorUnaPersona() {
        return Arbitraries.strings().withCharRange('a', 'z').withChars(' ', 'ñ', 'á').ofMinLength(1).ofMaxLength(40)
                .map(texto -> "Producto " + texto);
    }

    @Property
    void armonizarDosVecesDaLoMismoQueUna(@ForAll("descripcionesDelProveedor") String descripcion) {
        String una = NombreDeProductoUtil.armonizar(descripcion);

        assertThat(NombreDeProductoUtil.armonizar(una)).isEqualTo(una);
    }

    @Property
    void elNombreArmonizadoNoTieneEspaciosDeMas(@ForAll("descripcionesDelProveedor") String descripcion) {
        String armonizado = NombreDeProductoUtil.armonizar(descripcion);

        assertThat(armonizado).doesNotContain("  ").isEqualTo(armonizado.strip());
    }

    @Property
    void unNombreEscritoPorUnaPersonaSoloPierdeLosEspaciosDeMas(@ForAll("nombresEscritosPorUnaPersona") String escrito) {
        assertThat(NombreDeProductoUtil.armonizar(escrito)).isEqualTo(escrito.strip().replaceAll("\\s+", " "));
    }
}
