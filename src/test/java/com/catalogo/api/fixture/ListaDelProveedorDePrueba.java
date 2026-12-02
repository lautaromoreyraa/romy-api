package com.catalogo.api.fixture;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

public final class ListaDelProveedorDePrueba {

    public enum Formato {
        XLS,
        XLSX
    }

    public static final Object[] TITULOS_DEL_PROVEEDOR = {
            "Código", "Descripcion", "Scanner", "Unidad", " Precio  ", "I.V.A.", " Precio c/ IVA "
    };

    private final Workbook libro;
    private final Sheet hoja;
    private int siguienteFila;

    private ListaDelProveedorDePrueba(Formato formato) {
        this.libro = formato == Formato.XLS ? new HSSFWorkbook() : new XSSFWorkbook();
        this.hoja = libro.createSheet("Lista");
        this.siguienteFila = 0;
    }

    public static ListaDelProveedorDePrueba vacia(Formato formato) {
        return new ListaDelProveedorDePrueba(formato);
    }

    public static ListaDelProveedorDePrueba delProveedor(Formato formato) {
        return new ListaDelProveedorDePrueba(formato)
                .fila(null, "LIBRERIA MAYORISTA EFREN LOPEZ S.A.")
                .fila(null, "LISTA MAYORISTA C/IVA")
                .fila(null, "Av. Siempre Viva 742")
                .fila(null, "FECHA: 20/11/2026")
                .filaSinCeldas()
                .filaSinCeldas()
                .fila(TITULOS_DEL_PROVEEDOR);
    }

    public static ListaDelProveedorDePrueba delProveedor() {
        return delProveedor(Formato.XLSX);
    }

    public ListaDelProveedorDePrueba fila(Object... celdas) {
        Row fila = hoja.createRow(siguienteFila++);
        for (int i = 0; i < celdas.length; i++) {
            Object valor = celdas[i];
            if (valor instanceof Number numero) {
                fila.createCell(i).setCellValue(numero.doubleValue());
            } else if (valor != null) {
                fila.createCell(i).setCellValue(valor.toString());
            }
        }
        return this;
    }

    public ListaDelProveedorDePrueba articulo(Object codigo, String descripcion, Object ean, Object precioConIva) {
        return fila(codigo, descripcion, ean, "Unidades", "$ 1,00", "21,00", precioConIva);
    }

    public ListaDelProveedorDePrueba filaSinCeldas() {
        siguienteFila++;
        return this;
    }

    public ListaDelProveedorDePrueba filaConCeldasVacias() {
        return fila("", "  ", "", "", "", "", "");
    }

    public ListaDelProveedorDePrueba otraHoja(Object[]... filas) {
        Sheet otra = libro.createSheet("Otra " + libro.getNumberOfSheets());
        for (int i = 0; i < filas.length; i++) {
            Row fila = otra.createRow(i);
            for (int j = 0; j < filas[i].length; j++) {
                Object valor = filas[i][j];
                if (valor instanceof Number numero) {
                    fila.createCell(j).setCellValue(numero.doubleValue());
                } else if (valor != null) {
                    fila.createCell(j).setCellValue(valor.toString());
                }
            }
        }
        return this;
    }

    public int proximaFilaComoLaMuestraExcel() {
        return siguienteFila + 1;
    }

    public byte[] bytes() {
        try (ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            libro.write(salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public InputStream comoStream() {
        return new ByteArrayInputStream(bytes());
    }
}
