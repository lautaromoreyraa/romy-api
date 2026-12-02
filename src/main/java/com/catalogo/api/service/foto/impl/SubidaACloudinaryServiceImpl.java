package com.catalogo.api.service.foto.impl;

import com.catalogo.api.service.foto.SubidaACloudinaryService;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class SubidaACloudinaryServiceImpl implements SubidaACloudinaryService {

    private static final Duration TIEMPO_MAXIMO = Duration.ofSeconds(30);
    private static final Pattern SECURE_URL = Pattern.compile("\"secure_url\"\\s*:\\s*\"([^\"]+)\"");

    private final String nube;
    private final String claveApi;
    private final String secretoApi;
    private final String carpeta;
    private final Clock reloj;
    private final HttpClient cliente = HttpClient.newBuilder().connectTimeout(TIEMPO_MAXIMO).build();

    public SubidaACloudinaryServiceImpl(
            @Value("${app.cloudinary.cloud-name}") String nube,
            @Value("${app.cloudinary.api-key}") String claveApi,
            @Value("${app.cloudinary.api-secret}") String secretoApi,
            @Value("${app.cloudinary.carpeta}") String carpeta,
            Clock reloj) {
        this.nube = nube == null ? "" : nube.strip();
        this.claveApi = claveApi == null ? "" : claveApi.strip();
        this.secretoApi = secretoApi == null ? "" : secretoApi.strip();
        this.carpeta = carpeta;
        this.reloj = reloj;
    }

    @Override
    public boolean configurada() {
        return !nube.isEmpty() && !claveApi.isEmpty() && !secretoApi.isEmpty();
    }

    @Override
    public String subirDesdeUrl(String url, String publicId) {
        Map<String, String> firmados = new TreeMap<>();
        firmados.put("folder", carpeta);
        firmados.put("overwrite", "false");
        firmados.put("public_id", publicId);
        firmados.put("timestamp", String.valueOf(reloj.instant().getEpochSecond()));
        String aFirmar = firmados.entrySet().stream()
                .map(entrada -> entrada.getKey() + "=" + entrada.getValue())
                .collect(Collectors.joining("&"));

        Map<String, String> formulario = new TreeMap<>(firmados);
        formulario.put("file", url);
        formulario.put("api_key", claveApi);
        formulario.put("signature", sha1(aFirmar + secretoApi));
        String cuerpo = formulario.entrySet().stream()
                .map(entrada -> entrada.getKey() + "=" + URLEncoder.encode(entrada.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));

        HttpRequest pedido = HttpRequest.newBuilder(URI.create("https://api.cloudinary.com/v1_1/" + nube + "/image/upload"))
                .timeout(TIEMPO_MAXIMO)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(cuerpo))
                .build();
        HttpResponse<String> respuesta;
        try {
            respuesta = cliente.send(pedido, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Se interrumpió la subida a Cloudinary", e);
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo hablar con Cloudinary: " + e.getMessage(), e);
        }
        Matcher secureUrl = SECURE_URL.matcher(respuesta.body() == null ? "" : respuesta.body());
        if (respuesta.statusCode() != 200 || !secureUrl.find()) {
            throw new IllegalStateException("Cloudinary respondió " + respuesta.statusCode());
        }
        return secureUrl.group(1).replace("\\/", "/");
    }

    private static String sha1(String texto) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("La JVM no tiene SHA-1", e);
        }
    }
}
