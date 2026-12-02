package com.catalogo.api.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public final class CloudinaryUtil {

    private static final Pattern SECURE_URL = Pattern.compile("\"secure_url\"\\s*:\\s*\"([^\"]+)\"");

    private CloudinaryUtil() {
    }

    public static String firmar(Map<String, String> parametros, String secreto) {
        String aFirmar = new TreeMap<>(parametros).entrySet().stream()
                .map(entrada -> entrada.getKey() + "=" + entrada.getValue())
                .collect(Collectors.joining("&"));
        try {
            byte[] resumen = MessageDigest.getInstance("SHA-1").digest((aFirmar + secreto).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(resumen);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("La JVM no tiene SHA-1", e);
        }
    }

    public static Optional<String> direccionSegura(String respuesta, String nube) {
        if (respuesta == null) {
            return Optional.empty();
        }
        Matcher encontrada = SECURE_URL.matcher(respuesta);
        if (!encontrada.find()) {
            return Optional.empty();
        }
        String direccion = encontrada.group(1).replace("\\/", "/");
        return direccion.startsWith("https://res.cloudinary.com/" + nube + "/") ? Optional.of(direccion) : Optional.empty();
    }
}
