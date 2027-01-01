package com.catalogo.api.service.adminAuth.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.catalogo.api.fixture.RelojDePrueba;
import java.time.Duration;
import java.time.Instant;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class LimiteDeIntentosServiceImplPropiedadesTest {

    private static final String IP = "203.0.113.7";
    private static final String OTRA_IP = "198.51.100.23";

    private static LimiteDeIntentosServiceImpl nuevoLimite(int intentosMaximos) {
        return new LimiteDeIntentosServiceImpl(
                new RelojDePrueba(Instant.parse("2026-12-01T12:00:00Z")), intentosMaximos, Duration.ofMinutes(15));
    }

    private static Stream<Arguments> hastaElMaximo() {
        return combinaciones(19);
    }

    private static Stream<Arguments> pasandoElMaximo() {
        return combinaciones(40);
    }

    private static Stream<Arguments> combinaciones(int intentos) {
        return IntStream.rangeClosed(1, 20).boxed()
                .flatMap(maximo -> IntStream.rangeClosed(0, intentos).mapToObj(cantidad -> Arguments.of(maximo, cantidad)));
    }

    @ParameterizedTest
    @MethodSource("hastaElMaximo")
    void laSiguienteReservaSeConcedeSiYSoloSiTodaviaNoSeLlegoAlMaximo(int intentosMaximos, int reservasPrevias) {
        LimiteDeIntentosServiceImpl limite = nuevoLimite(intentosMaximos);
        int reservas = Math.min(reservasPrevias, intentosMaximos);

        for (int i = 0; i < reservas; i++) {
            limite.reservarIntento(IP);
        }

        assertThat(limite.reservarIntento(IP)).isEqualTo(reservas < intentosMaximos);
    }

    @ParameterizedTest
    @MethodSource("pasandoElMaximo")
    void nuncaSeConcedenMasReservasQueElMaximo(int intentosMaximos, int pedidas) {
        LimiteDeIntentosServiceImpl limite = nuevoLimite(intentosMaximos);

        int concedidas = 0;
        for (int i = 0; i < pedidas; i++) {
            if (limite.reservarIntento(IP)) {
                concedidas++;
            }
        }

        assertThat(concedidas).isEqualTo(Math.min(pedidas, intentosMaximos));
    }

    @ParameterizedTest
    @MethodSource("pasandoElMaximo")
    void ningunaCantidadDeIntentosDeUnaIpBloqueaAOtra(int intentosMaximos, int intentos) {
        LimiteDeIntentosServiceImpl limite = nuevoLimite(intentosMaximos);

        for (int i = 0; i < intentos; i++) {
            limite.reservarIntento(IP);
        }

        assertThat(limite.reservarIntento(OTRA_IP)).isTrue();
    }
}
