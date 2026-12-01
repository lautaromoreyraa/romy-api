package com.catalogo.api.util;

import jakarta.servlet.http.HttpServletRequest;

public final class IpDelClienteUtil {

    private static final String IP_DE_CLOUDFLARE = "CF-Connecting-IP";
    private static final int LARGO_MAXIMO = 64;

    private IpDelClienteUtil() {
    }

    public static String de(HttpServletRequest pedido) {
        String ip = pedido.getHeader(IP_DE_CLOUDFLARE);
        String elegida = ip == null || ip.isBlank() ? pedido.getRemoteAddr() : ip.strip();
        return elegida.length() > LARGO_MAXIMO ? elegida.substring(0, LARGO_MAXIMO) : elegida;
    }
}
