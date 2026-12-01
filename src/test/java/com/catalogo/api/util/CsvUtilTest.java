package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class CsvUtilTest {

    @Test
    void separaLasFilasPorSaltoDeLineaYLosCamposPorComa() {
        List<List<String>> filas = CsvUtil.leer("codigo,precio\nA1,100\nB2,200\n");

        assertThat(filas).containsExactly(
                List.of("codigo", "precio"),
                List.of("A1", "100"),
                List.of("B2", "200"));
    }

    @Test
    void leeLaUltimaFilaAunqueNoTermineEnSaltoDeLinea() {
        List<List<String>> filas = CsvUtil.leer("codigo,precio\nA1,100");

        assertThat(filas).containsExactly(
                List.of("codigo", "precio"),
                List.of("A1", "100"));
    }

    @Test
    void aceptaFinDeLineaDeWindows() {
        List<List<String>> filas = CsvUtil.leer("codigo,precio\r\nA1,100\r\nB2,200\r\n");

        assertThat(filas).containsExactly(
                List.of("codigo", "precio"),
                List.of("A1", "100"),
                List.of("B2", "200"));
    }

    @Test
    void unCampoEntreComillasPuedeTenerComasAdentro() {
        List<List<String>> filas = CsvUtil.leer("A1,\"$ 1.234,50\",Pizza\n");

        assertThat(filas).containsExactly(List.of("A1", "$ 1.234,50", "Pizza"));
    }

    @Test
    void unCampoEntreComillasPuedeTenerSaltosDeLineaAdentro() {
        List<List<String>> filas = CsvUtil.leer("A1,\"Muzzarella\ncon aceitunas\",100\nB2,Fugazza,200\n");

        assertThat(filas).containsExactly(
                List.of("A1", "Muzzarella\ncon aceitunas", "100"),
                List.of("B2", "Fugazza", "200"));
    }

    @Test
    void unCampoEntreComillasPuedeTenerSaltosDeLineaDeWindowsAdentro() {
        List<List<String>> filas = CsvUtil.leer("A1,\"linea uno\r\nlinea dos\",100\r\n");

        assertThat(filas).containsExactly(List.of("A1", "linea uno\r\nlinea dos", "100"));
    }

    @Test
    void lasComillasDoblesRepetidasSonUnaComillaEscapada() {
        List<List<String>> filas = CsvUtil.leer("A1,\"Pizza \"\"especial\"\", grande\",100\n");

        assertThat(filas).containsExactly(List.of("A1", "Pizza \"especial\", grande", "100"));
    }

    @Test
    void unCampoEntreComillasVacioEsUnTextoVacio() {
        List<List<String>> filas = CsvUtil.leer("A1,\"\",100\n");

        assertThat(filas).containsExactly(List.of("A1", "", "100"));
    }

    @Test
    void conservaLosCamposVaciosEnElMedioYAlFinal() {
        List<List<String>> filas = CsvUtil.leer("A1,,100,\n");

        assertThat(filas).containsExactly(List.of("A1", "", "100", ""));
    }

    @Test
    void ignoraElBomDelPrincipio() {
        List<List<String>> filas = CsvUtil.leer("﻿codigo,precio\nA1,100\n");

        assertThat(filas.get(0).get(0)).isEqualTo("codigo");
        assertThat(filas).containsExactly(
                List.of("codigo", "precio"),
                List.of("A1", "100"));
    }

    @Test
    void descartaLasFilasCompletamenteVacias() {
        List<List<String>> filas = CsvUtil.leer("codigo,precio\n\nA1,100\r\n\r\nB2,200\n\n");

        assertThat(filas).containsExactly(
                List.of("codigo", "precio"),
                List.of("A1", "100"),
                List.of("B2", "200"));
    }

    @Test
    void unTextoVacioNoTieneFilas() {
        assertThat(CsvUtil.leer("")).isEmpty();
    }

    @Test
    void conservaLasTildesYLosEspaciosDeLosCampos() {
        List<List<String>> filas = CsvUtil.leer("Código, Precio ,Producto\n");

        assertThat(filas).containsExactly(List.of("Código", " Precio ", "Producto"));
    }
}
