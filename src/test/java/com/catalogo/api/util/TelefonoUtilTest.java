package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class TelefonoUtilTest {

    @Test
    void unCelularDeDiezDigitosSinPrefijosQuedaCon549Adelante() {
        assertThat(TelefonoUtil.normalizar("3624123456")).contains("5493624123456");
    }

    @Test
    void sacaElCeroDeLaCaracteristicaYElQuinceDespuesDeElla() {
        assertThat(TelefonoUtil.normalizar("0362 15 4123456")).contains("5493624123456");
    }

    @Test
    void unNumeroInternacionalConMasYEspaciosYGuionesQuedaIgual() {
        assertThat(TelefonoUtil.normalizar("+54 9 362 412-3456")).contains("5493624123456");
    }

    @Test
    void unNumeroDeBuenosAiresConParentesisYQuinceQuedaNormalizado() {
        assertThat(TelefonoUtil.normalizar("(011) 15-1234-5678")).contains("5491112345678");
    }

    @Test
    void unNumeroYaNormalizadoNoCambia() {
        assertThat(TelefonoUtil.normalizar("5493624123456")).contains("5493624123456");
    }

    @Test
    void sacaElDobleCeroInternacionalDelPrincipio() {
        assertThat(TelefonoUtil.normalizar("00 54 9 362 4123456")).contains("5493624123456");
    }

    @Test
    void conCincuentaYCuatroSinElNueveQuedaIgualQueConElNueve() {
        assertThat(TelefonoUtil.normalizar("54 362 4123456")).contains("5493624123456");
    }

    @Test
    void conCaracteristicaDeCuatroDigitosSacaElQuinceQueVieneDespues() {
        assertThat(TelefonoUtil.normalizar("03756 15 412345")).contains("5493756412345");
    }

    @Test
    void conCaracteristicaDeTresDigitosSacaElQuinceQueVieneDespues() {
        assertThat(TelefonoUtil.normalizar("0351 15 6123456")).contains("5493516123456");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "abc", "123", "362412345", "36241234567", "36241234567890", "361123456789"})
    void unNumeroQueNoEsUnCelularArgentinoDaVacio(String telefono) {
        assertThat(TelefonoUtil.normalizar(telefono)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
            "3624123456, 5493624123456",
            "362-412-3456, 5493624123456",
            "(362) 4123456, 5493624123456",
            "+5493624123456, 5493624123456",
            "011 1234 5678, 5491112345678",
            "11 15 1234 5678, 5491112345678"
    })
    void ignoraTodoLoQueNoSeaDigito(String telefono, String esperado) {
        assertThat(TelefonoUtil.normalizar(telefono)).contains(esperado);
    }
}
