package com.catalogo.api.service.adminAuth.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.catalogo.api.fixture.RelojDePrueba;
import java.time.Duration;
import java.time.Instant;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

class LimiteDeIntentosServiceImplPropiedadesTest {

    private static final String IP = "203.0.113.7";
    private static final String OTRA_IP = "198.51.100.23";

    private static LimiteDeIntentosServiceImpl nuevoLimite(int intentosMaximos) {
        return new LimiteDeIntentosServiceImpl(
                new RelojDePrueba(Instant.parse("2026-12-01T12:00:00Z")), intentosMaximos, Duration.ofMinutes(15));
    }

    @Property
    void laSiguienteReservaSeConcedeSiYSoloSiTodaviaNoSeLlegoAlMaximo(
            @ForAll @IntRange(min = 1, max = 20) int intentosMaximos,
            @ForAll @IntRange(min = 0, max = 19) int reservasPrevias) {
        LimiteDeIntentosServiceImpl limite = nuevoLimite(intentosMaximos);
        int reservas = Math.min(reservasPrevias, intentosMaximos);

        for (int i = 0; i < reservas; i++) {
            limite.reservarIntento(IP);
        }

        assertThat(limite.reservarIntento(IP)).isEqualTo(reservas < intentosMaximos);
    }

    @Property
    void nuncaSeConcedenMasReservasQueElMaximo(
            @ForAll @IntRange(min = 1, max = 20) int intentosMaximos,
            @ForAll @IntRange(min = 0, max = 40) int pedidas) {
        LimiteDeIntentosServiceImpl limite = nuevoLimite(intentosMaximos);

        int concedidas = 0;
        for (int i = 0; i < pedidas; i++) {
            if (limite.reservarIntento(IP)) {
                concedidas++;
            }
        }

        assertThat(concedidas).isEqualTo(Math.min(pedidas, intentosMaximos));
    }

    @Property
    void ningunaCantidadDeIntentosDeUnaIpBloqueaAOtra(
            @ForAll @IntRange(min = 1, max = 20) int intentosMaximos,
            @ForAll @IntRange(min = 0, max = 40) int intentos) {
        LimiteDeIntentosServiceImpl limite = nuevoLimite(intentosMaximos);

        for (int i = 0; i < intentos; i++) {
            limite.reservarIntento(IP);
        }

        assertThat(limite.reservarIntento(OTRA_IP)).isTrue();
    }
}
