package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.catalogo.api.fixture.ListaDelProveedorDePrueba;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CodigosDeArticuloTest {

    @ParameterizedTest
    @ValueSource(strings = {"A.B", "A_B", "A-B", "12345678901234567890"})
    void admitePuntoGuionYGuionBajoYHastaVeinteCaracteres(String codigo) {
        var lista = ListaDelProveedorDePrueba.delProveedor().articulo(codigo, "PAPEL", "1", "$ 200,00");
        var lectura = ListaDelProveedorUtil.leer(lista.comoStream());

        assertThat(lectura.filas()).extracting(FilaDeLista::codigo).containsExactly(codigo);
        assertThat(lectura.filasInvalidas()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"A\\B", "A B", "123456789012345678901"})
    void descartaLaFilaConBarraInversaEspacioOVeintiunCaracteres(String codigo) {
        var lista = ListaDelProveedorDePrueba.delProveedor().articulo(codigo, "PAPEL", "1", "$ 200,00")
                .articulo("OK", "PAPEL", "2", "$ 100,00");
        var lectura = ListaDelProveedorUtil.leer(lista.comoStream());

        assertThat(lectura.filas()).extracting(FilaDeLista::codigo).containsExactly("OK");
        assertThat(lectura.filasInvalidas()).containsExactly(8);
    }
}
