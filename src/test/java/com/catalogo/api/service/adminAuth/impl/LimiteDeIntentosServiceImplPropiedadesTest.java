package com.catalogo.api.service.adminAuth.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.catalogo.api.exception.DemasiadosIntentosException;
import com.catalogo.api.fixture.RelojDePrueba;
import java.time.Duration;
import java.time.Instant;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

class LimiteDeIntentosServiceImplPropiedadesTest {

    private static final String IP = "203.0.113.7";
    private static final String OTRA_IP = "198.51.100.23";

    private static boolean estaBloqueada(LimiteDeIntentosServiceImpl limite, String ip) {
        try {
            limite.exigirNoBloqueada(ip);
            return false;
        } catch (DemasiadosIntentosException e) {
            return true;
        }
    }

    private static LimiteDeIntentosServiceImpl nuevoLimite(int intentosMaximos) {
        return new LimiteDeIntentosServiceImpl(
                new RelojDePrueba(Instant.parse("2026-12-01T12:00:00Z")), intentosMaximos, Duration.ofMinutes(15));
    }

    @Property
    void laIpQuedaBloqueadaSiYSoloSiLlegaAlMaximoDeFallos(
            @ForAll @IntRange(min = 1, max = 20) int intentosMaximos,
            @ForAll @IntRange(min = 0, max = 19) int fallosPrevios) {
        LimiteDeIntentosServiceImpl limite = nuevoLimite(intentosMaximos);
        int fallos = Math.min(fallosPrevios, intentosMaximos);

        for (int i = 0; i < fallos; i++) {
            limite.registrarFallo(IP);
        }

        assertThat(estaBloqueada(limite, IP)).isEqualTo(fallos >= intentosMaximos);
    }

    @Property
    void ningunaCantidadDeFallosDeUnaIpBloqueaAOtra(
            @ForAll @IntRange(min = 1, max = 20) int intentosMaximos,
            @ForAll @IntRange(min = 0, max = 40) int fallos) {
        LimiteDeIntentosServiceImpl limite = nuevoLimite(intentosMaximos);

        for (int i = 0; i < fallos; i++) {
            limite.registrarFallo(IP);
        }

        assertThat(estaBloqueada(limite, OTRA_IP)).isFalse();
    }
}
