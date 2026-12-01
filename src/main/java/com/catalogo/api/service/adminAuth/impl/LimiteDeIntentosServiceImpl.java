package com.catalogo.api.service.adminAuth.impl;

import com.catalogo.api.exception.DemasiadosIntentosException;
import com.catalogo.api.service.adminAuth.LimiteDeIntentosService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class LimiteDeIntentosServiceImpl implements LimiteDeIntentosService {

    private static final int TOPE_DE_IPS = 10_000;

    private record Fallos(int cantidad, Instant primero, Instant bloqueadaHasta) {
    }

    private final Clock reloj;
    private final int intentosMaximos;
    private final Duration bloqueo;
    private final Map<String, Fallos> fallosPorIp = new ConcurrentHashMap<>();

    public LimiteDeIntentosServiceImpl(
            Clock reloj,
            @Value("${app.login.intentos-maximos}") int intentosMaximos,
            @Value("${app.login.bloqueo}") Duration bloqueo) {
        this.reloj = reloj;
        this.intentosMaximos = intentosMaximos;
        this.bloqueo = bloqueo;
    }

    @Override
    public void exigirNoBloqueada(String ip) {
        Fallos fallos = fallosPorIp.get(ip);
        if (fallos == null) {
            return;
        }
        if (vencidos(fallos, reloj.instant())) {
            fallosPorIp.remove(ip, fallos);
            return;
        }
        if (fallos.bloqueadaHasta() != null) {
            throw new DemasiadosIntentosException();
        }
    }

    @Override
    public void registrarFallo(String ip) {
        Instant ahora = reloj.instant();
        if (fallosPorIp.size() >= TOPE_DE_IPS) {
            fallosPorIp.entrySet().removeIf(entrada -> vencidos(entrada.getValue(), ahora));
        }
        if (fallosPorIp.size() >= TOPE_DE_IPS) {
            fallosPorIp.entrySet().removeIf(entrada -> entrada.getValue().bloqueadaHasta() == null);
        }
        fallosPorIp.compute(ip, (clave, anteriores) -> {
            Fallos previos = anteriores == null || vencidos(anteriores, ahora) ? null : anteriores;
            int cantidad = previos == null ? 1 : previos.cantidad() + 1;
            Instant primero = previos == null ? ahora : previos.primero();
            Instant bloqueadaHasta = cantidad >= intentosMaximos ? ahora.plus(bloqueo) : null;
            return new Fallos(cantidad, primero, bloqueadaHasta);
        });
    }

    @Override
    public void registrarExito(String ip) {
        fallosPorIp.remove(ip);
    }

    private boolean vencidos(Fallos fallos, Instant ahora) {
        Instant fin = fallos.bloqueadaHasta() != null ? fallos.bloqueadaHasta() : fallos.primero().plus(bloqueo);
        return !ahora.isBefore(fin);
    }
}
