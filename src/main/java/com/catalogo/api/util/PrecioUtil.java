package com.catalogo.api.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

public final class PrecioUtil {

    private static final Pattern ESPACIOS = Pattern.compile("[\\s\\u00A0\\u2007\\u202F]+");
    private static final Pattern MILES_CON_PUNTO = Pattern.compile("\\d{1,3}(\\.\\d{3})+");
    private static final Pattern SOLO_DIGITOS_Y_UN_PUNTO = Pattern.compile("\\d+(\\.\\d+)?|\\.\\d+");

    private PrecioUtil() {
    }

    public static Optional<BigDecimal> interpretar(String texto) {
        if (texto == null) {
            return Optional.empty();
        }

        String limpio = ESPACIOS.matcher(texto).replaceAll("");
        if (limpio.toUpperCase(Locale.ROOT).startsWith("ARS")) {
            limpio = limpio.substring(3);
        }
        limpio = limpio.replace("$", "");
        if (limpio.isEmpty()) {
            return Optional.empty();
        }

        String numero = aNotacionConPunto(limpio);
        if (numero == null || !SOLO_DIGITOS_Y_UN_PUNTO.matcher(numero).matches()) {
            return Optional.empty();
        }
        return Optional.of(new BigDecimal(numero).setScale(2, RoundingMode.HALF_UP));
    }

    private static String aNotacionConPunto(String texto) {
        int ultimoPunto = texto.lastIndexOf('.');
        int ultimaComa = texto.lastIndexOf(',');

        if (ultimoPunto >= 0 && ultimaComa >= 0) {
            if (ultimaComa > ultimoPunto) {
                return sinSeparadorDeMiles(texto.substring(0, ultimaComa), '.') + "." + texto.substring(ultimaComa + 1);
            }
            return sinSeparadorDeMiles(texto.substring(0, ultimoPunto), ',') + "." + texto.substring(ultimoPunto + 1);
        }
        if (ultimaComa >= 0) {
            return texto.indexOf(',') == ultimaComa ? texto.replace(',', '.') : null;
        }
        if (ultimoPunto >= 0 && MILES_CON_PUNTO.matcher(texto).matches()) {
            return texto.replace(".", "");
        }
        return texto;
    }

    private static String sinSeparadorDeMiles(String parteEntera, char separador) {
        String sin = parteEntera.replace(String.valueOf(separador), "");
        return sin.indexOf('.') >= 0 || sin.indexOf(',') >= 0 ? "x" : sin;
    }
}
