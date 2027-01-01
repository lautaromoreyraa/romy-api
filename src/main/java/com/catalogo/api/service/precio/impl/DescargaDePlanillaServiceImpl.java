package com.catalogo.api.service.precio.impl;

import com.catalogo.api.exception.PlanillaDePreciosException;
import com.catalogo.api.service.precio.DescargaDePlanillaService;
import com.catalogo.api.util.DireccionPublicaUtil;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.function.Predicate;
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
    private static final int MAX_REDIRECCIONES = 3;

    private final HttpClient cliente = HttpClient.newBuilder()
            .connectTimeout(ESPERA)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    private final Predicate<URI> permitida;

    public DescargaDePlanillaServiceImpl() {
        this(DireccionPublicaUtil::esHttpsPublica);
    }

    DescargaDePlanillaServiceImpl(Predicate<URI> permitida) {
        this.permitida = permitida;
    }

    private record Resultado(String csv, URI destino) {
    }

    @Override
    public String descargar(String url) {
        long limite = System.nanoTime() + ESPERA.toNanos();
        URI direccion;
        try {
            direccion = URI.create(url.strip());
        } catch (IllegalArgumentException e) {
            throw new PlanillaDePreciosException("No se pudo descargar la planilla de precios");
        }
        for (int redirecciones = 0; redirecciones <= MAX_REDIRECCIONES; redirecciones++) {
            Resultado resultado = descargar(direccion, limite);
            if (resultado.destino() == null) {
                return resultado.csv();
            }
            direccion = resultado.destino();
        }
        throw new PlanillaDePreciosException("No se pudo descargar la planilla de precios");
    }

    private Resultado descargar(URI direccion, long limite) {
        if (!permitida.test(direccion)) {
            throw new PlanillaDePreciosException("No se pudo descargar la planilla de precios");
        }
        long restante = limite - System.nanoTime();
        if (restante <= 0) {
            throw new PlanillaDePreciosException("La planilla de precios no respondió a tiempo");
        }
        HttpRequest pedido;
        try {
            pedido = HttpRequest.newBuilder(direccion).timeout(Duration.ofNanos(restante)).GET().build();
        } catch (IllegalArgumentException e) {
            throw new PlanillaDePreciosException("No se pudo descargar la planilla de precios");
        }

        CompletableFuture<HttpResponse<InputStream>> respuesta =
                cliente.sendAsync(pedido, HttpResponse.BodyHandlers.ofInputStream());
        CompletableFuture<Resultado> descarga = respuesta.thenApplyAsync(DescargaDePlanillaServiceImpl::leer);
        try {
            return descarga.get(restante, TimeUnit.NANOSECONDS);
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

    private static Resultado leer(HttpResponse<InputStream> respuesta) {
        try (InputStream cuerpo = respuesta.body()) {
            if (esRedireccion(respuesta.statusCode())) {
                String destino = respuesta.headers().firstValue("Location")
                        .orElseThrow(() -> new PlanillaDePreciosException("No se pudo descargar la planilla de precios"));
                try {
                    return new Resultado(null, respuesta.uri().resolve(destino));
                } catch (IllegalArgumentException e) {
                    throw new PlanillaDePreciosException("No se pudo descargar la planilla de precios");
                }
            }
            if (respuesta.statusCode() != 200) {
                throw new PlanillaDePreciosException(
                        "La planilla de precios respondió con el estado " + respuesta.statusCode());
            }
            byte[] leido = cuerpo.readNBytes(TOPE_EN_BYTES + 1);
            if (leido.length > TOPE_EN_BYTES) {
                throw new PlanillaDePreciosException("La planilla de precios supera los 2 MB");
            }
            return new Resultado(new String(leido, StandardCharsets.UTF_8), null);
        } catch (IOException e) {
            throw new PlanillaDePreciosException("No se pudo leer la planilla de precios", e);
        }
    }

    private static boolean esRedireccion(int estado) {
        return switch (estado) {
            case 301, 302, 303, 307, 308 -> true;
            default -> false;
        };
    }

    private static void cortar(CompletableFuture<HttpResponse<InputStream>> respuesta, CompletableFuture<Resultado> descarga) {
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
