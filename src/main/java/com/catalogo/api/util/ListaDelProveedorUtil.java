package com.catalogo.api.util;

import com.catalogo.api.exception.ListaDelProveedorInvalidaException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.openxml4j.util.ZipSecureFile;

public final class ListaDelProveedorUtil {

    private static final String CODIGO = "codigo";
    private static final String DESCRIPCION = "descripcion";
    private static final String SCANNER = "scanner";
    private static final String PRECIO_CON_IVA = "precioc/iva";
    private static final BigDecimal PRECIO_MAXIMO = new BigDecimal("9999999999.99");
    private static final int LARGO_CODIGO = 20;
    private static final int LARGO_EAN = 30;
    private static final int LARGO_DESCRIPCION = 255;
    private static final int FILAS_MAXIMAS = 100_000;
    private static final int FILAS_INVALIDAS_INFORMADAS = 200;
    private static final double INFLADO_MINIMO = 0.05;
    private static final long ENTRADA_MAXIMA = 20L * 1024 * 1024;

    static {
        ZipSecureFile.setMinInflateRatio(INFLADO_MINIMO);
        ZipSecureFile.setMaxEntrySize(ENTRADA_MAXIMA);
    }

    private record Columnas(int codigo, int descripcion, int ean, int precio) {
    }

    private ListaDelProveedorUtil() {
    }

    public static LecturaDeLista leer(InputStream archivo) {
        try (Workbook libro = abrir(archivo)) {
            Sheet hoja = libro.getNumberOfSheets() > 0 ? libro.getSheetAt(0) : null;
            if (hoja == null) {
                throw sinTitulos();
            }
            return leerHoja(hoja);
        } catch (ListaDelProveedorInvalidaException e) {
            throw e;
        } catch (Exception e) {
            throw errorDeLectura(e);
        }
    }

    private static Workbook abrir(InputStream archivo) {
        try {
            return WorkbookFactory.create(archivo);
        } catch (Exception e) {
            throw errorDeLectura(e);
        }
    }

    private static ListaDelProveedorInvalidaException errorDeLectura(Exception error) {
        for (Throwable causa = error; causa != null; causa = causa.getCause()) {
            if (causa.getMessage() != null && causa.getMessage().contains("MAX_ENTRY_SIZE")) {
                return new ListaDelProveedorInvalidaException(
                        "La lista es demasiado grande: cada hoja del Excel puede ocupar hasta 20 MB.");
            }
        }
        return new ListaDelProveedorInvalidaException("No se pudo leer el archivo: tiene que ser un Excel (.xls o .xlsx).");
    }

    private static LecturaDeLista leerHoja(Sheet hoja) {
        Columnas columnas = null;
        int filaDeTitulos = -1;
        for (Row fila : hoja) {
            columnas = columnasDe(fila);
            if (columnas != null) {
                filaDeTitulos = fila.getRowNum();
                break;
            }
        }
        if (columnas == null) {
            throw sinTitulos();
        }
        if (hoja.getLastRowNum() > FILAS_MAXIMAS) {
            throw new ListaDelProveedorInvalidaException(
                    "La lista tiene más de " + FILAS_MAXIMAS + " filas: revisá que sea la del proveedor.");
        }

        List<FilaDeLista> filas = new ArrayList<>();
        List<Integer> invalidas = new ArrayList<>();
        Set<String> vistos = new HashSet<>();
        for (int numero = filaDeTitulos + 1; numero <= hoja.getLastRowNum(); numero++) {
            Row fila = hoja.getRow(numero);
            if (fila == null) {
                continue;
            }
            String codigo = texto(fila.getCell(columnas.codigo()));
            String descripcion = texto(fila.getCell(columnas.descripcion()));
            String ean = texto(fila.getCell(columnas.ean()));
            Cell celdaDePrecio = fila.getCell(columnas.precio());
            String precioComoTexto = texto(celdaDePrecio);
            if (codigo.isEmpty() && descripcion.isEmpty() && ean.isEmpty() && precioComoTexto.isEmpty()) {
                continue;
            }
            Optional<BigDecimal> precio = precio(celdaDePrecio);
            boolean valida = codigo.matches("\\d{1," + LARGO_CODIGO + "}")
                    && precio.isPresent()
                    && precio.get().signum() > 0
                    && precio.get().compareTo(PRECIO_MAXIMO) <= 0
                    && vistos.add(codigo);
            if (!valida) {
                if (invalidas.size() < FILAS_INVALIDAS_INFORMADAS) {
                    invalidas.add(numero + 1);
                }
                continue;
            }
            filas.add(new FilaDeLista(codigo, limpiarDescripcion(descripcion),
                    ean.isEmpty() ? null : recortar(ean, LARGO_EAN), precio.get()));
        }
        if (filas.isEmpty()) {
            throw new ListaDelProveedorInvalidaException("La lista no tiene ningún artículo válido.");
        }
        return new LecturaDeLista(List.copyOf(filas), List.copyOf(invalidas));
    }

    private static Columnas columnasDe(Row fila) {
        int codigo = -1;
        int descripcion = -1;
        int ean = -1;
        int precio = -1;
        for (Cell celda : fila) {
            String titulo = normalizar(texto(celda));
            switch (titulo) {
                case CODIGO -> codigo = celda.getColumnIndex();
                case DESCRIPCION -> descripcion = celda.getColumnIndex();
                case SCANNER -> ean = celda.getColumnIndex();
                case PRECIO_CON_IVA -> precio = celda.getColumnIndex();
                default -> {
                }
            }
        }
        if (codigo < 0 || precio < 0) {
            return null;
        }
        return new Columnas(codigo, descripcion, ean, precio);
    }

    private static String normalizar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("\\s+", "")
                .toLowerCase(Locale.ROOT);
    }

    private static CellType tipo(Cell celda) {
        return celda.getCellType() == CellType.FORMULA ? celda.getCachedFormulaResultType() : celda.getCellType();
    }

    private static String texto(Cell celda) {
        if (celda == null) {
            return "";
        }
        return switch (tipo(celda)) {
            case NUMERIC -> {
                BigDecimal numero = BigDecimal.valueOf(celda.getNumericCellValue()).stripTrailingZeros();
                yield numero.scale() <= 0 ? numero.toBigInteger().toString() : numero.toPlainString();
            }
            case STRING -> celda.getStringCellValue().replace('\u00a0', ' ').strip();
            case BOOLEAN -> String.valueOf(celda.getBooleanCellValue());
            default -> "";
        };
    }

    private static Optional<BigDecimal> precio(Cell celda) {
        if (celda == null) {
            return Optional.empty();
        }
        if (tipo(celda) == CellType.NUMERIC) {
            return Optional.of(BigDecimal.valueOf(celda.getNumericCellValue()).setScale(2, RoundingMode.HALF_UP));
        }
        String texto = texto(celda);
        return texto.isEmpty() ? Optional.empty() : PrecioUtil.interpretar(texto);
    }

    private static String limpiarDescripcion(String descripcion) {
        String sinAsteriscos = descripcion.replaceFirst("^\\*+", "").replaceAll("\\s+", " ").strip();
        return recortar(sinAsteriscos, LARGO_DESCRIPCION);
    }

    private static String recortar(String texto, int largo) {
        return texto.length() > largo ? texto.substring(0, largo).strip() : texto;
    }

    private static ListaDelProveedorInvalidaException sinTitulos() {
        return new ListaDelProveedorInvalidaException(
                "No se encontró la fila de títulos de la lista: tiene que tener las columnas «Código» y «Precio c/ IVA».");
    }
}
