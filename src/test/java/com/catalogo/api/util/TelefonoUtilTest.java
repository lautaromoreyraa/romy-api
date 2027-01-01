package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class TelefonoUtilTest {

    @Test
    void unCelularDeDiezDigitosSinPrefijosQuedaCon549Adelante() {
        assertThat(TelefonoUtil.normalizar("3624632790")).contains("5493624632790");
    }

    @Test
    void sacaElCeroDeLaCaracteristicaYElQuinceDespuesDeElla() {
        assertThat(TelefonoUtil.normalizar("0362 15 4632790")).contains("5493624632790");
    }

    @Test
    void unNumeroInternacionalConMasYEspaciosYGuionesQuedaIgual() {
        assertThat(TelefonoUtil.normalizar("+54 9 362 463-2790")).contains("5493624632790");
    }

    @Test
    void unNumeroDeBuenosAiresConParentesisYQuinceQuedaNormalizado() {
        assertThat(TelefonoUtil.normalizar("(011) 15-5823-4917")).contains("5491158234917");
    }

    @Test
    void unNumeroYaNormalizadoNoCambia() {
        assertThat(TelefonoUtil.normalizar("5493624632790")).contains("5493624632790");
    }

    @Test
    void sacaElDobleCeroInternacionalDelPrincipio() {
        assertThat(TelefonoUtil.normalizar("00 54 9 362 4632790")).contains("5493624632790");
    }

    @Test
    void conCincuentaYCuatroSinElNueveQuedaIgualQueConElNueve() {
        assertThat(TelefonoUtil.normalizar("54 362 4632790")).contains("5493624632790");
    }

    @Test
    void conCaracteristicaDeCuatroDigitosSacaElQuinceQueVieneDespues() {
        assertThat(TelefonoUtil.normalizar("03756 15 412345")).contains("5493756412345");
    }

    @Test
    void conCaracteristicaDeTresDigitosSacaElQuinceQueVieneDespues() {
        assertThat(TelefonoUtil.normalizar("0351 15 6234987")).contains("5493516234987");
    }

    @Test
    void aceptaElCelularDeRomy() {
        assertThat(TelefonoUtil.normalizar("362 4632790")).contains("5493624632790");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "abc", "123", "362412345", "36241234567", "36241234567890", "361123456789"})
    void unNumeroQueNoEsUnCelularArgentinoDaVacio(String telefono) {
        assertThat(TelefonoUtil.normalizar(telefono)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
            "3624632790, 5493624632790",
            "362-463-2790, 5493624632790",
            "(362) 4632790, 5493624632790",
            "+5493624632790, 5493624632790",
            "011 5823 4917, 5491158234917",
            "11 15 5823 4917, 5491158234917"
    })
    void ignoraTodoLoQueNoSeaDigito(String telefono, String esperado) {
        assertThat(TelefonoUtil.normalizar(telefono)).contains(esperado);
    }

    @ParameterizedTest
    @CsvSource({
            "3624582937, 5493624582937",
            "+54 9 362 549-1736, 5493625491736",
            "0362 15 4987123, 5493624987123",
            "362-458-2937, 5493624582937",
            "3794256718, 5493794256718",
            "+54 9 379 482-6153, 5493794826153",
            "0379 15 4582613, 5493794582613",
            "1158234917, 5491158234917",
            "+54 9 11 6729-3854, 5491167293854",
            "011 15 4587-2391, 5491145872391",
            "3516234987, 5493516234987",
            "+54 9 351 739-4826, 5493517394826",
            "0351 15 6482937, 5493516482937",
            "3416723845, 5493416723845",
            "+54 9 341 573-8264, 5493415738264",
            "0341 15 6592847, 5493416592847"
    })
    void aceptaCelularesRealesDeResistenciaCorrientesCabaCordobaYRosarioEnCualquierFormato(
            String telefono, String esperado) {
        assertThat(TelefonoUtil.normalizar(telefono)).contains(esperado);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "099 1234567",
            "361 4582937",
            "0361 15 4582937",
            "+54 9 361 458-2937",
            "300 4582937",
            "399 4582937",
            "201 4582937",
            "200 4123456",
            "200 4632790",
            "10 45829371"
    })
    void rechazaUnaCaracteristicaQueNoExisteEnElPlanArgentino(String telefono) {
        assertThat(TelefonoUtil.normalizar(telefono)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "362 4111111",
            "0362 15 4000000",
            "+54 9 362 422-2222",
            "11 55555555",
            "011 15 4511-1111",
            "379 4999999",
            "351 7777777",
            "341 6000000"
    })
    void rechazaUnNumeroDeRellenoConLosUltimosSeisDigitosIguales(String telefono) {
        assertThat(TelefonoUtil.normalizar(telefono)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "11 51234567",
            "11 52345678",
            "011 15 5345-6789",
            "351 3456789",
            "341 2345678",
            "0351 15 2345678"
    })
    void rechazaUnaEscaleraDeSieteDigitosQueSube(String telefono) {
        assertThat(TelefonoUtil.normalizar(telefono)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "11 47654321",
            "11 49876543",
            "+54 9 11 4876-5432",
            "351 9876543",
            "351 7654321",
            "341 8765432"
    })
    void rechazaUnaEscaleraDeSieteDigitosQueBaja(String telefono) {
        assertThat(TelefonoUtil.normalizar(telefono)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"3756 123456", "3756 456789", "3756 654321", "362 4123456", "3624234567", "3416123456", "1145123456", "0362 15 465-4321"})
    void rechazaUnaSecuenciaDeSeisDigitosAlFinal(String telefono) {
        assertThat(TelefonoUtil.normalizar(telefono)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"3624512345", "3624954321", "3416523456", "1145465432"})
    void unaEscaleraDeCincoDigitosAlFinalNoEsRelleno(String telefono) {
        assertThat(TelefonoUtil.normalizar(telefono)).contains("549" + telefono);
    }

    @ParameterizedTest
    @ValueSource(strings = {"3624511111", "3794222220", "1158333331"})
    void cincoDigitosIgualesAlFinalNoSonRelleno(String telefono) {
        assertThat(TelefonoUtil.normalizar(telefono)).contains("549" + telefono);
    }
}
