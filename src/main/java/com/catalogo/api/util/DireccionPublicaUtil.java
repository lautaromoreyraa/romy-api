package com.catalogo.api.util;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.Locale;

public final class DireccionPublicaUtil {

    private DireccionPublicaUtil() {
    }

    public static boolean esHttpsPublica(URI direccion) {
        String host = direccion.getHost();
        if (!"https".equalsIgnoreCase(direccion.getScheme()) || host == null || direccion.getUserInfo() != null) {
            return false;
        }
        String nombre = host.toLowerCase(Locale.ROOT).replaceFirst("\\.$", "");
        if (nombre.equals("localhost") || nombre.endsWith(".localhost")) {
            return false;
        }
        try {
            return sonPublicas(InetAddress.getAllByName(host));
        } catch (UnknownHostException e) {
            return false;
        }
    }

    public static boolean sonPublicas(InetAddress... direcciones) {
        return direcciones.length > 0 && Arrays.stream(direcciones).allMatch(DireccionPublicaUtil::esPublica);
    }

    private static boolean esPublica(InetAddress direccion) {
        if (direccion.isAnyLocalAddress() || direccion.isLoopbackAddress() || direccion.isSiteLocalAddress()
                || direccion.isLinkLocalAddress() || direccion.isMulticastAddress()) {
            return false;
        }
        byte[] bytes = direccion.getAddress();
        int primero = Byte.toUnsignedInt(bytes[0]);
        int segundo = Byte.toUnsignedInt(bytes[1]);
        int tercero = Byte.toUnsignedInt(bytes[2]);
        if (bytes.length == 4) {
            return primero != 0 && primero < 224
                    && !(primero == 100 && segundo >= 64 && segundo <= 127)
                    && !(primero == 192 && segundo == 0 && (tercero == 0 || tercero == 2))
                    && !(primero == 198 && (segundo == 18 || segundo == 19))
                    && !(primero == 198 && segundo == 51 && tercero == 100)
                    && !(primero == 203 && segundo == 0 && tercero == 113);
        }
        return (primero & 0xe0) == 0x20
                && !(primero == 0x20 && segundo == 0x01 && tercero == 0x0d && Byte.toUnsignedInt(bytes[3]) == 0xb8);
    }
}
