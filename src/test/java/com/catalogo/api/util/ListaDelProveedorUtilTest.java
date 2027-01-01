package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.catalogo.api.config.ConfiguracionDePoi;
import org.junit.jupiter.api.BeforeAll;

import com.catalogo.api.exception.ListaDelProveedorInvalidaException;
import com.catalogo.api.fixture.ListaDelProveedorDePrueba;
import com.catalogo.api.fixture.ListaDelProveedorDePrueba.Formato;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class ListaDelProveedorUtilTest {

    @BeforeAll
    static void configurarPoi() {
        new ConfiguracionDePoi().configurar();
    }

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
                .articulo("123456789012345678901", "CODIGO LARGO", "3501179316110", "$ 100,00"));

        assertThat(lectura.filasInvalidas()).containsExactly(11);
        assertThat(lectura.filas()).extracting(FilaDeLista::codigo).containsExactly("33754");
    }

    @ParameterizedTest
    @EnumSource(Formato.class)
    void conservaElCodigoAbcDelProveedor(Formato formato) {
        LecturaDeLista lectura = leer(ListaDelProveedorDePrueba.delProveedor(formato)
                .articulo("ABC", "PAPEL", "1", "$ 200,00"));

        assertThat(unica(lectura).codigo()).isEqualTo("ABC");
        assertThat(lectura.filasInvalidas()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"../1", "A/B", "A B"})
    void unCodigoConSeparadoresDeRutaOEspaciosHaceInvalidaLaFila(String codigo) {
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
                .articulo("123456789012345678901", "CODIGO LARGO", "1", "$ 100,00")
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

    private static final String NO_ES_UN_EXCEL = "No se pudo leer el archivo: tiene que ser un Excel (.xls o .xlsx).";
    private static final int MEGA = 1024 * 1024;

    private static byte[] conLaHojaInfladaA(byte[] xlsx, int bytesDeRelleno) throws IOException {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        try (ZipInputStream entrada = new ZipInputStream(new ByteArrayInputStream(xlsx));
             ZipOutputStream nuevo = new ZipOutputStream(salida)) {
            ZipEntry parte;
            while ((parte = entrada.getNextEntry()) != null) {
                byte[] contenido = entrada.readAllBytes();
                if (parte.getName().equals("xl/worksheets/sheet1.xml")) {
                    contenido = conComentarioDeRelleno(new String(contenido, StandardCharsets.UTF_8), bytesDeRelleno);
                }
                nuevo.putNextEntry(new ZipEntry(parte.getName()));
                nuevo.write(contenido);
                nuevo.closeEntry();
            }
        }
        return salida.toByteArray();
    }

    private static byte[] conComentarioDeRelleno(String hoja, int bytesDeRelleno) {
        String alfabeto = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        Random azar = new Random(42);
        StringBuilder relleno = new StringBuilder(bytesDeRelleno);
        for (int i = 0; i < bytesDeRelleno; i++) {
            relleno.append(alfabeto.charAt(azar.nextInt(alfabeto.length())));
        }
        int finDeLaDeclaracion = hoja.indexOf("?>") + 2;
        return (hoja.substring(0, finDeLaDeclaracion) + "<!--" + relleno + "-->" + hoja.substring(finDeLaDeclaracion))
                .getBytes(StandardCharsets.UTF_8);
    }

    private static ListaDelProveedorDePrueba listaValida() {
        return ListaDelProveedorDePrueba.delProveedor(Formato.XLSX)
                .articulo("33754", "BOLIGRAFO", "3501179316109", "$ 100,00");
    }

    @Test
    void unExcelConUnaEntradaDeMasDe20MegasDescomprimidaFallaConUnMensajeQueDiceQueEsDemasiadoGrande()
            throws IOException {
        byte[] inflado = conLaHojaInfladaA(listaValida().bytes(), 21 * MEGA);

        assertThatThrownBy(() -> ListaDelProveedorUtil.leer(new ByteArrayInputStream(inflado)))
                .isInstanceOf(ListaDelProveedorInvalidaException.class)
                .satisfies(error -> {
                    assertThat(error.getMessage()).isNotEqualTo(NO_ES_UN_EXCEL);
                    assertThat(error.getMessage()).contains("20 MB");
                });
    }

    @Test
    void unExcelConUnaEntradaDeMenosDe20MegasDescomprimidaSeLee() throws IOException {
        byte[] grande = conLaHojaInfladaA(listaValida().bytes(), 19 * MEGA);

        LecturaDeLista lectura = ListaDelProveedorUtil.leer(new ByteArrayInputStream(grande));

        assertThat(unica(lectura).codigo()).isEqualTo("33754");
    }
}
