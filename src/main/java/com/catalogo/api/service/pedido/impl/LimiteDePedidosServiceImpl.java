package com.catalogo.api.service.pedido.impl;

import com.catalogo.api.exception.DemasiadosIntentosException;
import com.catalogo.api.service.pedido.LimiteDePedidosService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class LimiteDePedidosServiceImpl implements LimiteDePedidosService {

    private static final int PEDIDOS_POR_HORA = 5;
    private static final Duration VENTANA = Duration.ofHours(1);
    private static final int TOPE_DE_IPS = 10_000;

    private final Clock reloj;
    private final Map<String, Deque<Instant>> pedidosPorIp = new HashMap<>();

    public LimiteDePedidosServiceImpl(Clock reloj) {
        this.reloj = reloj;
    }

    @Override
    public synchronized void registrar(String ip) {
        Instant ahora = reloj.instant();
        Instant desde = ahora.minus(VENTANA);
        if (pedidosPorIp.size() >= TOPE_DE_IPS) {
            pedidosPorIp.values().forEach(pedidos -> descartarViejos(pedidos, desde));
            pedidosPorIp.values().removeIf(Deque::isEmpty);
        }
        Deque<Instant> recientes = pedidosPorIp.computeIfAbsent(ip, clave -> new ArrayDeque<>());
        descartarViejos(recientes, desde);
        if (recientes.size() >= PEDIDOS_POR_HORA) {
            throw new DemasiadosIntentosException("Hiciste muchos pedidos seguidos. Probá de nuevo en una hora.");
        }
        recientes.addLast(ahora);
    }

    private static void descartarViejos(Deque<Instant> pedidos, Instant desde) {
        while (!pedidos.isEmpty() && !pedidos.peekFirst().isAfter(desde)) {
            pedidos.pollFirst();
        }
    }
}
