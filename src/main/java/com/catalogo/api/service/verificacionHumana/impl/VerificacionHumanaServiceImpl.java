package com.catalogo.api.service.verificacionHumana.impl;

import com.catalogo.api.exception.VerificacionHumanaException;
import com.catalogo.api.service.verificacionHumana.VerificacionHumanaService;
import com.catalogo.api.util.TurnstileUtil;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class VerificacionHumanaServiceImpl implements VerificacionHumanaService {

    private static final URI SITEVERIFY = URI.create("https://challenges.cloudflare.com/turnstile/v0/siteverify");
    private static final Duration TIEMPO_MAXIMO = Duration.ofSeconds(5);

    private final String secreto;
    private final List<String> hostnames;
    private final boolean aceptaClaveDePrueba;
    private final HttpClient cliente = HttpClient.newBuilder().connectTimeout(TIEMPO_MAXIMO).build();

    public VerificacionHumanaServiceImpl(
            @Value("${app.turnstile.secret}") String secreto,
            @Value("${app.turnstile.hostnames}") String hostnames,
            Environment entorno) {
        this.secreto = secreto;
        this.aceptaClaveDePrueba = entorno.acceptsProfiles(Profiles.of("dev & !prod"));
        this.hostnames = Arrays.stream(hostnames.split(",")).map(String::strip).filter(host -> !host.isEmpty()).toList();
    }

    @Override
    public void verificar(String token, String ip, String accion) {
        String formulario = campo("secret", secreto) + "&" + campo("response", token) + "&" + campo("remoteip", ip);
        HttpRequest pedido = HttpRequest.newBuilder(SITEVERIFY)
                .timeout(TIEMPO_MAXIMO)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(formulario))
                .build();
        String cuerpo;
        try {
            cuerpo = cliente.send(pedido, HttpResponse.BodyHandlers.ofString()).body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new VerificacionHumanaException(e);
        } catch (Exception e) {
            log.warn("No se pudo consultar a Turnstile: {}", e.toString());
            throw new VerificacionHumanaException(e);
        }
        boolean aprobado = TurnstileUtil.aprobado(cuerpo, hostnames, accion)
                || aceptaClaveDePrueba && TurnstileUtil.aprobadoConClaveDePrueba(cuerpo);
        if (!aprobado) {
            throw new VerificacionHumanaException();
        }
    }

    private static String campo(String nombre, String valor) {
        return nombre + "=" + URLEncoder.encode(valor == null ? "" : valor, StandardCharsets.UTF_8);
    }
}
