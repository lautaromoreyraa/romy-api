package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.catalogo.api.exception.ListaDelProveedorInvalidaException;
import com.catalogo.api.fixture.ListaDelProveedorDePrueba;
import com.catalogo.api.fixture.ListaDelProveedorDePrueba.Formato;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class ListaDelProveedorUtilTest {

    private static LecturaDeLista leer(ListaDelProveedorDePrueba lista) {
        return ListaDelProveedorUtil.leer(lista.comoStream());
    }

    private static FilaDeLista unica(LecturaDeLista lectura) {
        assertThat(lectura.filas()).hasSize(1);
        return lectura.filas().getFirst();
    }

    @ParameterizedTest
    @EnumSource(Formato.class)
    void leeLaListaDelProveedorConSusSieteFilasDeEncabezadoEnXlsYEnXlsx(Formato formato) {
        LecturaDeLista lectura = leer(ListaDelProveedorDePrueba.delProveedor(formato)
                .articulo("33754", "**BOLIGRAFO PARKER URBAN PERLA RB F.BLK GB", "3501179316109", "$ 24.943,45"));

        FilaDeLista fila = unica(lectura);
        assertThat(fila.codigo()).isEqualTo("33754");
        assertThat(fila.descripcion()).isEqualTo("BOLIGRAFO PARKER URBAN PERLA RB F.BLK GB");
        assertThat(fila.ean()).isEqualTo("3501179316109");
        assertThat(fila.precioConIva()).isEqualByComparingTo("24943.45");
        assertThat(lectura.filasInvalidas()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(Formato.class)
    void leeElCodigoYElCodigoDeBarrasCuandoLaCeldaEsNumerica(Formato formato) {
        LecturaDeLista lectura = leer(ListaDelProveedorDePrueba.delProveedor(formato)
                .articulo(33754, "BOLIGRAFO", 3501179316109L, "$ 24.943,45"));

        FilaDeLista fila = unica(lectura);
        assertThat(fila.codigo()).isEqualTo("33754");
        assertThat(fila.ean()).isEqualTo("3501179316109");
    }

    @ParameterizedTest
    @EnumSource(Formato.class)
    void leeElPrecioCuandoLaCeldaEsNumerica(Formato formato) {
        LecturaDeLista lectura = leer(ListaDelProveedorDePrueba.delProveedor(formato)
                .articulo("33754", "BOLIGRAFO", "3501179316109", 24943.45));

        assertThat(unica(lectura).precioConIva()).isEqualByComparingTo("24943.45");
    }

    @ParameterizedTest
    @EnumSource(Formato.class)
    void unPrecioNumericoConMasDeDosDecimalesSeLeeComoLoMuestraLaLista(Formato formato) {
        LecturaDeLista lectura = leer(ListaDelProveedorDePrueba.delProveedor(formato)
                .articulo(33754, "**BOLIGRAFO PARKER URBAN PERLA RB F.BLK GB", "3501179316109", 24943.45304)
                .articulo(2589, "**ETIQUETA PRECIOS HUSAR H37232 sin lista", "7792564372329", 1096.1196400000001));

        assertThat(lectura.filas()).extracting(FilaDeLista::precioConIva)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("24943.45"), new BigDecimal("1096.12"));
    }

    @Test
    void leeElPrecioEscritoComoTextoConPesosYEspaciosAlrededor() {
        LecturaDeLista lectura = leer(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "BOLIGRAFO", "3501179316109", "   $ 24.943,45   "));

        assertThat(unica(lectura).precioConIva()).isEqualByComparingTo("24943.45");
    }

    @Test
    void elCodigoEscritoComoTextoConEspaciosAlrededorSeLeeSinLosEspacios() {
        LecturaDeLista lectura = leer(ListaDelProveedorDePrueba.delProveedor()
                .articulo("  33754 ", "BOLIGRAFO", "3501179316109", "$ 100,00"));

        assertThat(unica(lectura).codigo()).isEqualTo("33754");
    }

    @Test
    void usaLaColumnaPrecioConIvaYNoLaDelPrecioSinIva() {
        LecturaDeLista lectura = leer(ListaDelProveedorDePrueba.delProveedor()
                .fila("33754", "BOLIGRAFO", "3501179316109", "Unidades", "$ 20.614,42", "21,00", "$ 24.943,45"));

        assertThat(unica(lectura).precioConIva()).isEqualByComparingTo("24943.45");
    }

    @Test
    void quitaLosAsteriscosDelPrincipioYLosEspaciosDeLosBordesDeLaDescripcion() {
        LecturaDeLista lectura = leer(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "   **BOLIGRAFO PARKER URBAN   ", "3501179316109", "$ 100,00"));

        assertThat(unica(lectura).descripcion()).isEqualTo("BOLIGRAFO PARKER URBAN");
    }

    @Test
    void unArticuloSinCodigoDeBarrasEsValido() {
        LecturaDeLista lectura = leer(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "BOLIGRAFO", null, "$ 100,00"));

        FilaDeLista fila = unica(lectura);
        assertThat(fila.codigo()).isEqualTo("33754");
        assertThat(fila.ean()).isNullOrEmpty();
        assertThat(lectura.filasInvalidas()).isEmpty();
    }

    @Test
    void encuentraLaFilaDeTitulosSinDistinguirTildesMayusculasNiEspacios() {
        LecturaDeLista lectura = leer(ListaDelProveedorDePrueba.vacia(Formato.XLSX)
                .fila("  CODIGO ", " DESCRIPCIÓN", "scanner ", "PRECIO", "  precio C/ iva  ")
                .fila("33754", "BOLIGRAFO", "3501179316109", "$ 1,00", "$ 24.943,45"));

        FilaDeLista fila = unica(lectura);
        assertThat(fila.codigo()).isEqualTo("33754");
        assertThat(fila.descripcion()).isEqualTo("BOLIGRAFO");
        assertThat(fila.ean()).isEqualTo("3501179316109");
        assertThat(fila.precioConIva()).isEqualByComparingTo("24943.45");
    }

    @Test
    void encuentraLasColumnasEnCualquierOrdenEIgnoraLasDemas() {
        LecturaDeLista lectura = leer(ListaDelProveedorDePrueba.vacia(Formato.XLSX)
                .fila("Rubro", "Precio c/ IVA", "Scanner", "Stock", "Descripcion", "Código")
                .fila("Escritura", "$ 24.943,45", "3501179316109", "12", "BOLIGRAFO", "33754"));

        FilaDeLista fila = unica(lectura);
        assertThat(fila.codigo()).isEqualTo("33754");
        assertThat(fila.descripcion()).isEqualTo("BOLIGRAFO");
        assertThat(fila.ean()).isEqualTo("3501179316109");
        assertThat(fila.precioConIva()).isEqualByComparingTo("24943.45");
    }

    @Test
    void unaFilaDeArribaConSoloLaCeldaCodigoNoEsLaFilaDeTitulos() {
        LecturaDeLista lectura = leer(ListaDelProveedorDePrueba.vacia(Formato.XLSX)
                .fila("Código", "Cliente 4410")
                .fila("Fecha", "20/11/2026")
                .fila(ListaDelProveedorDePrueba.TITULOS_DEL_PROVEEDOR)
                .articulo("33754", "BOLIGRAFO", "3501179316109", "$ 24.943,45"));

        FilaDeLista fila = unica(lectura);
        assertThat(fila.codigo()).isEqualTo("33754");
        assertThat(fila.precioConIva()).isEqualByComparingTo("24943.45");
        assertThat(lectura.filasInvalidas()).isEmpty();
    }

    @Test
    void numeraLasFilasInvalidasComoLasMuestraExcelContandoElEncabezadoDelProveedor() {
        LecturaDeLista lectura = leer(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "BOLIGRAFO", "3501179316109", "$ 100,00")
                .articulo("", "SIN CODIGO", "3501179316110", "$ 100,00")
                .articulo("33756", "LAPIZ", "3501179316111", "$ 50,00"));

        assertThat(lectura.filasInvalidas()).containsExactly(9);
        assertThat(lectura.filas()).extracting(FilaDeLista::codigo).containsExactly("33754", "33756");
    }

    @Test
    void saltaLasFilasEnBlancoSinInformarlasYNumeraLasDemasPorSuPosicion() {
        LecturaDeLista lectura = leer(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "BOLIGRAFO", "3501179316109", "$ 100,00")
                .filaSinCeldas()
                .filaConCeldasVacias()
                .articulo("ABC", "CODIGO RARO", "3501179316110", "$ 100,00"));

        assertThat(lectura.filasInvalidas()).containsExactly(11);
        assertThat(lectura.filas()).extracting(FilaDeLista::codigo).containsExactly("33754");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ABC-1", "33754A", "x"})
    void unCodigoQueNoEsNumericoHaceInvalidaLaFila(String codigo) {
        LecturaDeLista lectura = leer(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "BOLIGRAFO", "3501179316109", "$ 100,00")
                .articulo(codigo, "OTRO", "3501179316110", "$ 100,00"));

        assertThat(lectura.filasInvalidas()).containsExactly(9);
        assertThat(lectura.filas()).extracting(FilaDeLista::codigo).containsExactly("33754");
    }

    @ParameterizedTest
    @ValueSource(strings = {"consultar", "", "   ", "$ 0,00", "0", "-5", "$ -100,00"})
    void unPrecioQueNoSeLeeOQueNoEsMayorQueCeroHaceInvalidaLaFila(String precio) {
        LecturaDeLista lectura = leer(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "BOLIGRAFO", "3501179316109", "$ 100,00")
                .articulo("33755", "OTRO", "3501179316110", precio));

        assertThat(lectura.filasInvalidas()).containsExactly(9);
        assertThat(lectura.filas()).extracting(FilaDeLista::codigo).containsExactly("33754");
    }

    @Test
    void unPrecioNumericoCeroONegativoHaceInvalidaLaFila() {
        LecturaDeLista lectura = leer(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "BOLIGRAFO", "3501179316109", "$ 100,00")
                .articulo("33755", "CERO", "3501179316110", 0)
                .articulo("33756", "NEGATIVO", "3501179316111", -12.5));

        assertThat(lectura.filasInvalidas()).containsExactly(9, 10);
        assertThat(lectura.filas()).extracting(FilaDeLista::codigo).containsExactly("33754");
    }

    @Test
    void conUnCodigoRepetidoValeLaPrimeraAparicionYLasSiguientesSonInvalidas() {
        LecturaDeLista lectura = leer(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "PRIMERO", "3501179316109", "$ 100,00")
                .articulo(33754, "SEGUNDO", "3501179316110", "$ 200,00")
                .articulo(" 33754 ", "TERCERO", "3501179316111", "$ 300,00"));

        FilaDeLista fila = unica(lectura);
        assertThat(fila.descripcion()).isEqualTo("PRIMERO");
        assertThat(fila.precioConIva()).isEqualByComparingTo("100.00");
        assertThat(lectura.filasInvalidas()).containsExactly(9, 10);
    }

    @Test
    void leeSoloLaPrimeraHoja() {
        LecturaDeLista lectura = leer(ListaDelProveedorDePrueba.delProveedor()
                .articulo("33754", "BOLIGRAFO", "3501179316109", "$ 100,00")
                .otraHoja(
                        ListaDelProveedorDePrueba.TITULOS_DEL_PROVEEDOR,
                        new Object[] {"99999", "DE OTRA HOJA", "", "Unidades", "$ 1,00", "21,00", "$ 5,00"}));

        assertThat(lectura.filas()).extracting(FilaDeLista::codigo).containsExactly("33754");
    }

    @Test
    void devuelveLasFilasEnElOrdenDeLaPlanilla() {
        LecturaDeLista lectura = leer(ListaDelProveedorDePrueba.delProveedor()
                .articulo("50000", "ZETA", "1", "$ 100,00")
                .articulo("10000", "ALFA", "2", "$ 100,00")
                .articulo("30000", "EME", "3", "$ 100,00"));

        assertThat(lectura.filas()).extracting(FilaDeLista::codigo).containsExactly("50000", "10000", "30000");
    }

    @Test
    void fallaSiNoEncuentraLaFilaDeTitulos() {
        ListaDelProveedorDePrueba lista = ListaDelProveedorDePrueba.vacia(Formato.XLSX)
                .fila(null, "LISTA MAYORISTA C/IVA")
                .fila("Código", "Descripcion", "Precio")
                .fila("33754", "BOLIGRAFO", "$ 100,00");

        assertThatThrownBy(() -> leer(lista))
                .isInstanceOf(ListaDelProveedorInvalidaException.class)
                .satisfies(error -> assertThat(error.getMessage()).isNotBlank());
    }

    @Test
    void fallaSiLaListaTieneSoloLosTitulos() {
        assertThatThrownBy(() -> leer(ListaDelProveedorDePrueba.delProveedor()))
                .isInstanceOf(ListaDelProveedorInvalidaException.class)
                .satisfies(error -> assertThat(error.getMessage()).isNotBlank());
    }

    @Test
    void fallaSiNoQuedaNingunaFilaValida() {
        ListaDelProveedorDePrueba lista = ListaDelProveedorDePrueba.delProveedor()
                .articulo("ABC", "CODIGO RARO", "1", "$ 100,00")
                .articulo("33754", "SIN PRECIO", "2", "consultar");

        assertThatThrownBy(() -> leer(lista))
                .isInstanceOf(ListaDelProveedorInvalidaException.class)
                .satisfies(error -> assertThat(error.getMessage()).isNotBlank());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Código,Precio c/ IVA\n33754,100\n", "", "no es un excel"})
    void fallaSiElArchivoNoEsUnExcel(String contenido) {
        ByteArrayInputStream archivo = new ByteArrayInputStream(contenido.getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> ListaDelProveedorUtil.leer(archivo))
                .isInstanceOf(ListaDelProveedorInvalidaException.class)
                .satisfies(error -> assertThat(error.getMessage()).isNotBlank());
    }
}
