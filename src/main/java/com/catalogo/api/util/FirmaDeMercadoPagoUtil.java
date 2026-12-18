package com.catalogo.api.util;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class FirmaDeMercadoPagoUtil {

    private static final String ALGORITMO = "HmacSHA256";
    private static final long MILISEGUNDOS_DESDE = 1_000_000_000_000L;

    private FirmaDeMercadoPagoUtil() {
    }

    public static Optional<Instant> marcaDeTiempo(String xSignature) {
        String ts = parte(xSignature, "ts");
        if (ts == null || !ts.matches("\\d{1,19}")) {
            return Optional.empty();
        }
        try {
            long valor = Long.parseLong(ts);
            return Optional.of(valor >= MILISEGUNDOS_DESDE ? Instant.ofEpochMilli(valor) : Instant.ofEpochSecond(valor));
        } catch (NumberFormatException | java.time.DateTimeException e) {
            return Optional.empty();
        }
    }

    private static String parte(String xSignature, String buscada) {
        if (xSignature == null) {
            return null;
        }
        String encontrada = null;
        for (String parte : xSignature.split(",")) {
            String[] claveYValor = parte.split("=", 2);
            if (claveYValor.length == 2 && claveYValor[0].strip().equals(buscada)) {
                if (encontrada != null) {
                    return null;
                }
                encontrada = claveYValor[1].strip();
            }
        }
        return encontrada;
    }

    public static boolean valida(String xSignature, String xRequestId, String dataId, String secreto) {
        if (xSignature == null || secreto == null || secreto.isBlank()) {
            return false;
        }
        String ts = parte(xSignature, "ts");
        String v1 = parte(xSignature, "v1");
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
