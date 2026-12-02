package com.catalogo.api.util;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class FirmaDeMercadoPagoUtil {

    private static final String ALGORITMO = "HmacSHA256";

    private FirmaDeMercadoPagoUtil() {
    }

    public static boolean valida(String xSignature, String xRequestId, String dataId, String secreto) {
        if (xSignature == null || secreto == null || secreto.isBlank()) {
            return false;
        }
        String ts = null;
        String v1 = null;
        for (String parte : xSignature.split(",")) {
            String[] claveYValor = parte.split("=", 2);
            if (claveYValor.length != 2) {
                continue;
            }
            String clave = claveYValor[0].strip();
            String valor = claveYValor[1].strip();
            if (clave.equals("ts")) {
                ts = valor;
            } else if (clave.equals("v1")) {
                v1 = valor;
            }
        }
        if (ts == null || ts.isEmpty() || v1 == null || v1.isEmpty()) {
            return false;
        }
        String id = dataId == null ? "" : dataId.toLowerCase(Locale.ROOT);
        String requestId = xRequestId == null ? "" : xRequestId;
        String manifiesto = "id:" + id + ";request-id:" + requestId + ";ts:" + ts + ";";
        byte[] esperada = hmac(manifiesto, secreto).getBytes(StandardCharsets.US_ASCII);
        byte[] recibida = v1.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(esperada, recibida);
    }

    private static String hmac(String texto, String secreto) {
        try {
            Mac mac = Mac.getInstance(ALGORITMO);
            mac.init(new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), ALGORITMO));
            return HexFormat.of().formatHex(mac.doFinal(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 no está disponible", e);
        }
    }
}
