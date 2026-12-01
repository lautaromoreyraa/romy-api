package com.catalogo.api.util;

import java.util.ArrayList;
import java.util.List;

public final class CsvUtil {

    private static final char BOM = '﻿';

    private CsvUtil() {
    }

    public static List<List<String>> leer(String texto) {
        List<List<String>> filas = new ArrayList<>();
        if (texto == null || texto.isEmpty()) {
            return filas;
        }

        int inicio = texto.charAt(0) == BOM ? 1 : 0;
        List<String> fila = new ArrayList<>();
        StringBuilder campo = new StringBuilder();
        boolean entreComillas = false;
        boolean filaConContenido = false;

        for (int i = inicio; i < texto.length(); i++) {
            char c = texto.charAt(i);

            if (entreComillas) {
                if (c == '"') {
                    if (i + 1 < texto.length() && texto.charAt(i + 1) == '"') {
                        campo.append('"');
                        i++;
                    } else {
                        entreComillas = false;
                    }
                } else {
                    campo.append(c);
                }
                continue;
            }

            switch (c) {
                case '"' -> {
                    entreComillas = true;
                    filaConContenido = true;
                }
                case ',' -> {
                    fila.add(campo.toString());
                    campo.setLength(0);
                    filaConContenido = true;
                }
                case '\r' -> {
                    if (i + 1 < texto.length() && texto.charAt(i + 1) == '\n') {
                        i++;
                    }
                    cerrarFila(filas, fila, campo, filaConContenido);
                    fila = new ArrayList<>();
                    filaConContenido = false;
                }
                case '\n' -> {
                    cerrarFila(filas, fila, campo, filaConContenido);
                    fila = new ArrayList<>();
                    filaConContenido = false;
                }
                default -> {
                    campo.append(c);
                    filaConContenido = true;
                }
            }
        }
        cerrarFila(filas, fila, campo, filaConContenido);
        return filas;
    }

    private static void cerrarFila(List<List<String>> filas, List<String> fila, StringBuilder campo, boolean conContenido) {
        if (conContenido) {
            fila.add(campo.toString());
            filas.add(fila);
        }
        campo.setLength(0);
    }
}
