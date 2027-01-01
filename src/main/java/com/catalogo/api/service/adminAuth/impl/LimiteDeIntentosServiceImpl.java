package com.catalogo.api.service.adminAuth.impl;

import com.catalogo.api.service.adminAuth.LimiteDeIntentosService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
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
    private final LinkedHashMap<String, Fallos> fallosPorIp = new LinkedHashMap<>();

    public LimiteDeIntentosServiceImpl(
            Clock reloj,
            @Value("${app.login.intentos-maximos}") int intentosMaximos,
            @Value("${app.login.bloqueo}") Duration bloqueo) {
        this.reloj = reloj;
        this.intentosMaximos = intentosMaximos;
        this.bloqueo = bloqueo;
    }

    @Override
    public synchronized boolean reservarIntento(String ip) {
        Instant ahora = reloj.instant();
        Fallos previos = fallosPorIp.get(ip);
        if (previos != null && vencidos(previos, ahora)) {
            fallosPorIp.remove(ip);
            previos = null;
        }
        if (previos != null && previos.bloqueadaHasta() != null) {
            return false;
        }
        if (previos == null && fallosPorIp.size() >= TOPE_DE_IPS) {
            fallosPorIp.entrySet().removeIf(entrada -> vencidos(entrada.getValue(), ahora));
            if (fallosPorIp.size() >= TOPE_DE_IPS) {
                fallosPorIp.pollFirstEntry();
            }
        }
        int cantidad = previos == null ? 1 : previos.cantidad() + 1;
        Instant primero = previos == null ? ahora : previos.primero();
        Instant bloqueadaHasta = cantidad >= intentosMaximos ? ahora.plus(bloqueo) : null;
        fallosPorIp.put(ip, new Fallos(cantidad, primero, bloqueadaHasta));
        return true;
    }

    @Override
    public synchronized void cancelarReserva(String ip) {
        Fallos fallos = fallosPorIp.get(ip);
        if (fallos == null || fallos.bloqueadaHasta() != null) {
            return;
        }
        if (fallos.cantidad() <= 1 || vencidos(fallos, reloj.instant())) {
            fallosPorIp.remove(ip);
            return;
        }
        fallosPorIp.put(ip, new Fallos(fallos.cantidad() - 1, fallos.primero(), null));
    }

    @Override
    public synchronized void liberarIntento(String ip) {
        fallosPorIp.remove(ip);
    }

    private boolean vencidos(Fallos fallos, Instant ahora) {
        Instant fin = fallos.bloqueadaHasta() != null ? fallos.bloqueadaHasta() : fallos.primero().plus(bloqueo);
        return !ahora.isBefore(fin);
    }
}
