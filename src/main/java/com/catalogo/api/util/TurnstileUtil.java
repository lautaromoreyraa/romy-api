package com.catalogo.api.util;

import java.util.regex.Pattern;

public final class TurnstileUtil {

    private static final Pattern APROBADO = Pattern.compile("\"success\"\\s*:\\s*true\\b");

    private TurnstileUtil() {
    }

    public static boolean aprobado(String respuestaDeSiteverify) {
        return respuestaDeSiteverify != null && APROBADO.matcher(respuestaDeSiteverify).find();
    }
}
