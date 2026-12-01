package com.catalogo.api.service.precio.impl;

import com.catalogo.api.exception.PlanillaDePreciosException;
import com.catalogo.api.service.precio.DescargaDePlanillaService;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class DescargaDePlanillaServiceImpl implements DescargaDePlanillaService {

    static final Duration ESPERA = Duration.ofSeconds(5);
    static final int TOPE_EN_BYTES = 2 * 1024 * 1024;

    private final HttpClient cliente = HttpClient.newBuilder()
            .connectTimeout(ESPERA)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    @Override
    public String descargar(String url) {
        HttpRequest pedido;
        try {
            pedido = HttpRequest.newBuilder(URI.create(url.strip())).timeout(ESPERA).GET().build();
        } catch (IllegalArgumentException e) {
            throw new PlanillaDePreciosException("La dirección de la planilla de precios no es válida", e);
        }

        CompletableFuture<HttpResponse<InputStream>> respuesta =
                cliente.sendAsync(pedido, HttpResponse.BodyHandlers.ofInputStream());
        CompletableFuture<String> descarga = respuesta.thenApply(DescargaDePlanillaServiceImpl::leer);
        try {
            return descarga.get(ESPERA.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            cortar(respuesta, descarga);
            throw new PlanillaDePreciosException("La planilla de precios no respondió a tiempo", e);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof PlanillaDePreciosException propia) {
                throw propia;
            }
            throw new PlanillaDePreciosException("No se pudo descargar la planilla de precios", e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            cortar(respuesta, descarga);
            throw new PlanillaDePreciosException("Se interrumpió la descarga de la planilla de precios", e);
        }
    }

    private static String leer(HttpResponse<InputStream> respuesta) {
        try (InputStream cuerpo = respuesta.body()) {
            if (respuesta.statusCode() != 200) {
                throw new PlanillaDePreciosException(
                        "La planilla de precios respondió con el estado " + respuesta.statusCode());
            }
            byte[] leido = cuerpo.readNBytes(TOPE_EN_BYTES + 1);
            if (leido.length > TOPE_EN_BYTES) {
                throw new PlanillaDePreciosException("La planilla de precios supera los 2 MB");
            }
            return new String(leido, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new PlanillaDePreciosException("No se pudo leer la planilla de precios", e);
        }
    }

    private static void cortar(CompletableFuture<HttpResponse<InputStream>> respuesta, CompletableFuture<String> descarga) {
        descarga.cancel(true);
        if (respuesta.cancel(true) || respuesta.isCompletedExceptionally()) {
            return;
        }
        try {
            respuesta.join().body().close();
        } catch (IOException e) {
            log.debug("No se pudo cerrar la descarga cortada de la planilla", e);
        }
    }
}
