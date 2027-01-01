package com.catalogo.api.service.foto.impl;

import com.catalogo.api.dto.response.FirmaDeSubidaResponse;
import com.catalogo.api.exception.CloudinaryNoConfiguradoException;
import com.catalogo.api.service.foto.SubidaACloudinaryService;
import com.catalogo.api.util.CloudinaryUtil;
import com.catalogo.api.util.DireccionPublicaUtil;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class SubidaACloudinaryServiceImpl implements SubidaACloudinaryService {

    private static final Duration TIEMPO_MAXIMO = Duration.ofSeconds(30);
    private static final String FORMATOS_PERMITIDOS = "jpg,jpeg,png,webp";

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
    public FirmaDeSubidaResponse firmaDeSubida() {
        if (!configurada()) {
            throw new CloudinaryNoConfiguradoException();
        }
        long timestamp = reloj.instant().getEpochSecond();
        Map<String, String> parametros = Map.of(
                "allowed_formats", FORMATOS_PERMITIDOS,
                "folder", carpeta,
                "timestamp", String.valueOf(timestamp));
        String firma = CloudinaryUtil.firmar(parametros, secretoApi);
        return new FirmaDeSubidaResponse(nube, claveApi, timestamp, carpeta, FORMATOS_PERMITIDOS, firma);
    }

    @Override
    public String subirDesdeUrl(String url, String publicId) {
        try {
            if (!DireccionPublicaUtil.esHttpsPublica(URI.create(url))) {
                throw new IllegalStateException("No se pudo descargar la foto del proveedor");
            }
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("No se pudo descargar la foto del proveedor");
        }
        Map<String, String> firmados = new TreeMap<>();
        firmados.put("allowed_formats", FORMATOS_PERMITIDOS);
        firmados.put("folder", carpeta);
        firmados.put("overwrite", "false");
        firmados.put("public_id", publicId);
        firmados.put("timestamp", String.valueOf(reloj.instant().getEpochSecond()));
        Map<String, String> formulario = new TreeMap<>(firmados);
        formulario.put("file", url);
        formulario.put("api_key", claveApi);
        formulario.put("signature", CloudinaryUtil.firmar(firmados, secretoApi));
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
        if (respuesta.statusCode() != 200) {
            throw new IllegalStateException("Cloudinary respondió " + respuesta.statusCode());
        }
        return CloudinaryUtil.direccionSegura(respuesta.body(), nube)
                .orElseThrow(() -> new IllegalStateException("Cloudinary no devolvió una dirección de la nube propia"));
    }
}
