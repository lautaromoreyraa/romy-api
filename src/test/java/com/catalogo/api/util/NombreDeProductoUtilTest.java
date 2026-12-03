package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class NombreDeProductoUtilTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "LAPIZ COLOR PIZZINI BICOLOR X 24 | Lápiz Color Pizzini Bicolor x 24",
            "OLEO X 20 ML ACRILEX 325 NARANJA DE CADMIO | Óleo x 20 ml Acrilex 325 Naranja de Cadmio",
            "VASO TERMICO CONTIGO HURON 2.0 PINE BER 473ML | Vaso Térmico Contigo Huron 2.0 Pine Ber 473 ml",
            "ILUSTRACION 200GMS 63X88X100HJ | Ilustración 200 gms 63x88x100hj",
            "ESPIRAL PLASTICO 45 MM P/430 HS | Espiral Plástico 45 mm p/430 hs",
            "MAPA Nº5 POL X20H ASIA | Mapa Nº5 Pol x20 h Asia",
            "CONSTITUCION PROVINCIAL CHACO | Constitución Provincial Chaco",
            "ABACO DE 3 EJES - 30 FICHA | Ábaco de 3 Ejes - 30 Ficha",
            "BOLIGRAFO BIC AZUL | Bolígrafo BIC Azul",
            "CUADERNO ÉXITO AZUL | Cuaderno Éxito Azul",
            "TEMPERA SOLIDA LAPIZ SIFAP X2 PASTEL | Témpera Sólida Lápiz Sifap x2 Pastel"
    })
    void armonizaLasDescripcionesDelProveedor(String delProveedor, String esperado) {
        assertThat(NombreDeProductoUtil.armonizar(delProveedor)).isEqualTo(esperado);
    }

    @Test
    void dejaLosCodigosDeModeloEnMayusculas() {
        assertThat(NombreDeProductoUtil.armonizar("MOCHILA 18\" FOOTY C/LUZ LED BASKET F3253"))
                .isEqualTo("Mochila 18\" Footy c/luz LED Basket F3253");
    }

    @Test
    void separaLasPalabrasPegadasPorUnPuntoYDesarmaLasAbreviaturasConocidas() {
        assertThat(NombreDeProductoUtil.armonizar("CUADER T/D X 50 RIVAD.ABC LUNAR AZUL RAYA"))
                .isEqualTo("Cuaderno T/D x 50 Rivadavia ABC Lunar Azul Raya");
    }

    @Test
    void laPrimeraPalabraVaEnMayusculaAunqueSeaUnConector() {
        assertThat(NombreDeProductoUtil.armonizar("DE TODO UN POCO")).isEqualTo("De Todo Un Poco");
    }

    @Test
    void unNombreEscritoPorUnaPersonaNoSeToca() {
        assertThat(NombreDeProductoUtil.armonizar("Lapicera BIC Cristal azul")).isEqualTo("Lapicera BIC Cristal azul");
    }

    @Test
    void unaMinusculaSueltaEnUnaDescripcionEnMayusculasNoLaFrena() {
        assertThat(NombreDeProductoUtil.armonizar("CINTA FALLETINA Nº 1 x10M AMARILLO PATITO"))
                .isEqualTo("Cinta Falletina Nº 1 x10M Amarillo Patito");
    }

    @Test
    void juntaLosEspaciosRepetidosYSacaLosDeLasPuntas() {
        assertThat(NombreDeProductoUtil.armonizar("  GOMA   EVA  ")).isEqualTo("Goma EVA");
    }

    @Test
    void nullYVacioQuedanComoVienen() {
        assertThat(NombreDeProductoUtil.armonizar(null)).isNull();
        assertThat(NombreDeProductoUtil.armonizar("   ")).isEmpty();
    }
}
