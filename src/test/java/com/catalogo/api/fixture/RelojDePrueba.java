package com.catalogo.api.fixture;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

public class RelojDePrueba extends Clock {

    private final AtomicReference<Instant> ahora;

    public RelojDePrueba(Instant inicio) {
        this.ahora = new AtomicReference<>(inicio);
    }

    public void avanzar(Duration cuanto) {
        ahora.updateAndGet(instante -> instante.plus(cuanto));
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zona) {
        return this;
    }

    @Override
    public Instant instant() {
        return ahora.get();
    }
}
