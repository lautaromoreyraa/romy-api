package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ZonaDeEnvioUtilTest {

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "Plaza 25 de Mayo de Resistencia, -27.4513, -58.9867",
            "Barranqueras, -27.4833, -58.9333",
            "Fontana, -27.4167, -59.0333",
            "Puerto Vilelas, -27.5167, -58.9333"
    })
    void unPuntoDelGranResistenciaEstaDentro(String lugar, double latitud, double longitud) {
        assertThat(ZonaDeEnvioUtil.dentroDelGranResistencia(latitud, longitud)).isTrue();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "esquina sudoeste, -27.56, -59.08",
            "esquina sudeste, -27.56, -58.86",
            "esquina noroeste, -27.36, -59.08",
            "esquina noreste, -27.36, -58.86",
            "borde sur, -27.56, -58.97",
            "borde norte, -27.36, -58.97",
            "borde oeste, -27.46, -59.08",
            "borde este, -27.46, -58.86"
    })
    void losBordesDeLaZonaEstanIncluidos(String borde, double latitud, double longitud) {
        assertThat(ZonaDeEnvioUtil.dentroDelGranResistencia(latitud, longitud)).isTrue();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "apenas al sur, -27.5601, -58.97",
            "apenas al norte, -27.3599, -58.97",
            "apenas al oeste, -27.46, -59.0801",
            "apenas al este, -27.46, -58.8599",
            "Corrientes, -27.4692, -58.8306",
            "Buenos Aires, -34.6037, -58.3816",
            "coordenadas invertidas, -58.9867, -27.4513",
            "latitud positiva, 27.4513, -58.9867",
            "longitud positiva, -27.4513, 58.9867",
            "cero cero, 0, 0"
    })
    void unPuntoFueraDelRectanguloEstaFuera(String caso, double latitud, double longitud) {
        assertThat(ZonaDeEnvioUtil.dentroDelGranResistencia(latitud, longitud)).isFalse();
    }

    @Test
    void unaLatitudNaNEstaFuera() {
        assertThat(ZonaDeEnvioUtil.dentroDelGranResistencia(Double.NaN, -58.9867)).isFalse();
    }

    @Test
    void unaLongitudNaNEstaFuera() {
        assertThat(ZonaDeEnvioUtil.dentroDelGranResistencia(-27.4513, Double.NaN)).isFalse();
    }

    @Test
    void ambasCoordenadasNaNEstanFuera() {
        assertThat(ZonaDeEnvioUtil.dentroDelGranResistencia(Double.NaN, Double.NaN)).isFalse();
    }

    @Test
    void unaLatitudInfinitaEstaFuera() {
        assertThat(ZonaDeEnvioUtil.dentroDelGranResistencia(Double.POSITIVE_INFINITY, -58.9867)).isFalse();
        assertThat(ZonaDeEnvioUtil.dentroDelGranResistencia(Double.NEGATIVE_INFINITY, -58.9867)).isFalse();
    }

    @Test
    void unaLongitudInfinitaEstaFuera() {
        assertThat(ZonaDeEnvioUtil.dentroDelGranResistencia(-27.4513, Double.POSITIVE_INFINITY)).isFalse();
        assertThat(ZonaDeEnvioUtil.dentroDelGranResistencia(-27.4513, Double.NEGATIVE_INFINITY)).isFalse();
    }
}
