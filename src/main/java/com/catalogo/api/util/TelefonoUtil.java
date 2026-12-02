package com.catalogo.api.util;

import java.util.Optional;

public final class TelefonoUtil {

    private static final String PREFIJO_DE_CELULAR = "549";
    private static final int DIGITOS_NACIONALES = 10;
    private static final int DIGITOS_CON_QUINCE = 12;

    private TelefonoUtil() {
    }

    public static Optional<String> normalizar(String telefono) {
        if (telefono == null) {
            return Optional.empty();
        }
        String digitos = telefono.replaceAll("\\D", "");
        if (digitos.startsWith("00")) {
            digitos = digitos.substring(2);
        }
        if (digitos.startsWith(PREFIJO_DE_CELULAR) && digitos.length() == PREFIJO_DE_CELULAR.length() + DIGITOS_NACIONALES) {
            return Optional.of(digitos);
        }
        if (digitos.startsWith("54")) {
            digitos = digitos.substring(2);
            if (digitos.startsWith("9")) {
                digitos = digitos.substring(1);
            }
        }
        if (digitos.startsWith("0")) {
            digitos = digitos.substring(1);
        }
        if (digitos.length() == DIGITOS_CON_QUINCE) {
            digitos = sinQuince(digitos);
        }
        if (digitos.length() != DIGITOS_NACIONALES) {
            return Optional.empty();
        }
        return Optional.of(PREFIJO_DE_CELULAR + digitos);
    }

    private static String sinQuince(String digitos) {
        for (int posicion = 2; posicion <= 4; posicion++) {
            if (digitos.startsWith("15", posicion)) {
                return digitos.substring(0, posicion) + digitos.substring(posicion + 2);
            }
        }
        return digitos;
    }
}
