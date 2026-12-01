package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class PrecioUtilTest {

    private static void interpretaComo(String texto, String esperado) {
        Optional<BigDecimal> precio = PrecioUtil.interpretar(texto);

        assertThat(precio).as("interpretar(\"%s\")", texto).isPresent();
        assertThat(precio.get()).as("interpretar(\"%s\")", texto).isEqualTo(new BigDecimal(esperado));
        assertThat(precio.get().scale()).as("escala de interpretar(\"%s\")", texto).isEqualTo(2);
    }

    @Test
    void unEnteroSinSeparadoresQuedaConEscalaDos() {
        interpretaComo("1234", "1234.00");
    }

    @Test
    void conPuntoYComaLaComaFinalEsElDecimal() {
        interpretaComo("1.234,50", "1234.50");
    }

    @Test
    void conComaYPuntoElPuntoFinalEsElDecimal() {
        interpretaComo("1,234.50", "1234.50");
    }

    @Test
    void conVariosSeparadoresDeMilesYDecimalAlFinal() {
        interpretaComo("1.234.567,89", "1234567.89");
        interpretaComo("1,234,567.89", "1234567.89");
    }

    @Test
    void unaSolaComaEsDecimalPorqueEnArgentinaLaComaSeparaLosDecimales() {
        interpretaComo("1234,5", "1234.50");
        interpretaComo("0,99", "0.99");
    }

    @Test
    void unaSolaComaConTresDigitosDespuesTambienEsDecimalYSeRedondea() {
        interpretaComo("12,345", "12.35");
    }

    @Test
    void masDeUnaComaSinPuntoNoSeInterpreta() {
        assertThat(PrecioUtil.interpretar("1,234,567")).isEmpty();
    }

    @Test
    void unPuntoConGruposDeTresDigitosEsSeparadorDeMiles() {
        interpretaComo("1.234", "1234.00");
        interpretaComo("12.500", "12500.00");
        interpretaComo("1.234.567", "1234567.00");
    }

    @Test
    void unPuntoQueNoFormaGruposDeMilesEsDecimal() {
        interpretaComo("12.5", "12.50");
        interpretaComo("1.23", "1.23");
        interpretaComo("1234.5", "1234.50");
    }

    @Test
    void unPuntoConMasDeTresDigitosDespuesEsDecimalYSeRedondea() {
        interpretaComo("1.2345", "1.23");
    }

    @Test
    void redondeaHalfUpADosDecimales() {
        interpretaComo("0,005", "0.01");
        interpretaComo("0,004", "0.00");
        interpretaComo("10,125", "10.13");
    }

    @Test
    void quitaElSignoPesosYLosEspacios() {
        interpretaComo("$ 1.234,50", "1234.50");
        interpretaComo("$1234", "1234.00");
        interpretaComo("  1234,50  ", "1234.50");
        interpretaComo("1 234,50", "1234.50");
    }

    @Test
    void quitaElPrefijoArsSinDistinguirMayusculas() {
        interpretaComo("ARS 1.234,50", "1234.50");
        interpretaComo("ars1234", "1234.00");
        interpretaComo("Ars $ 100", "100.00");
    }

    @Test
    void ceroEsUnPrecioValido() {
        interpretaComo("0", "0.00");
        interpretaComo("$ 0,00", "0.00");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "$", "ARS", "$ ARS"})
    void unTextoVacioONuloNoEsUnPrecio(String texto) {
        assertThat(PrecioUtil.interpretar(texto)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"-100", "-1.234,50", "$ -100", "ARS -5", "-0,01"})
    void unPrecioNegativoNoSeInterpreta(String texto) {
        assertThat(PrecioUtil.interpretar(texto)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "12a", "consultar", "1.2.3", "12,5,", "1e3", "N/A", "#REF!", "5-", "1-2"})
    void unTextoNoNumericoNoSeInterpreta(String texto) {
        assertThat(PrecioUtil.interpretar(texto)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"--5", "+-5", "-+5", "++5", "$ --5"})
    void unTextoConMasDeUnSignoNoSeInterpreta(String texto) {
        assertThat(PrecioUtil.interpretar(texto)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "$ 8.500       | 8500.00",
            "$ 8.500,00    | 8500.00",
            "8500          | 8500.00",
            "8,500.00      | 8500.00",
            "ARS 8.500,5   | 8500.50"
    })
    void lasFormasHabitualesDeEscribirElMismoPrecioDanLoMismo(String texto, String esperado) {
        interpretaComo(texto, esperado);
    }

    @Test
    void unSignoMasSoloNoEsUnPrecio() {
        assertThat(PrecioUtil.interpretar("+5")).isEmpty();
    }

    @Test
    void quitaLosEspaciosNoSeparablesQueExportaUnaPlanillaEnEspanol() {
        interpretaComo("$\u00A01.234,50", "1234.50");
        interpretaComo("1\u202F234,50", "1234.50");
    }
}
