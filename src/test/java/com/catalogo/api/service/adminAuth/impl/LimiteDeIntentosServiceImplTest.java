package com.catalogo.api.service.adminAuth.impl;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.catalogo.api.exception.DemasiadosIntentosException;
import com.catalogo.api.fixture.RelojDePrueba;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LimiteDeIntentosServiceImplTest {

    private static final String IP = "203.0.113.7";
    private static final String OTRA_IP = "198.51.100.23";
    private static final int INTENTOS_MAXIMOS = 5;
    private static final Duration BLOQUEO = Duration.ofMinutes(15);

    private RelojDePrueba reloj;
    private LimiteDeIntentosServiceImpl limite;

    @BeforeEach
    void setUp() {
        reloj = new RelojDePrueba(Instant.parse("2026-12-01T12:00:00Z"));
        limite = new LimiteDeIntentosServiceImpl(reloj, INTENTOS_MAXIMOS, BLOQUEO);
    }

    private void fallar(String ip, int veces) {
        for (int i = 0; i < veces; i++) {
            limite.registrarFallo(ip);
        }
    }

    @Test
    void unaIpSinFallosNoEstaBloqueada() {
        assertThatCode(() -> limite.exigirNoBloqueada(IP)).doesNotThrowAnyException();
    }

    @Test
    void cuatroFallosTodaviaNoBloqueanLaIp() {
        fallar(IP, 4);

        assertThatCode(() -> limite.exigirNoBloqueada(IP)).doesNotThrowAnyException();
    }

    @Test
    void losFallosQueNoLleganAlMaximoSeOlvidanALosQuinceMinutosDelPrimero() {
        fallar(IP, 4);
        reloj.avanzar(BLOQUEO);
        limite.registrarFallo(IP);

        assertThatCode(() -> limite.exigirNoBloqueada(IP)).doesNotThrowAnyException();
    }

    @Test
    void losFallosDentroDeLosQuinceMinutosDelPrimeroSiguenSumando() {
        fallar(IP, 4);
        reloj.avanzar(BLOQUEO.minusSeconds(1));
        limite.registrarFallo(IP);

        assertThatThrownBy(() -> limite.exigirNoBloqueada(IP))
                .isInstanceOf(DemasiadosIntentosException.class);
    }

    @Test
    void alQuintoFalloLaIpQuedaBloqueada() {
        fallar(IP, 5);

        assertThatThrownBy(() -> limite.exigirNoBloqueada(IP))
                .isInstanceOf(DemasiadosIntentosException.class);
    }

    @Test
    void elBloqueoSigueVigenteUnSegundoAntesDeLosQuinceMinutosDelQuintoFallo() {
        fallar(IP, 4);
        reloj.avanzar(Duration.ofMinutes(10));
        limite.registrarFallo(IP);

        reloj.avanzar(Duration.ofMinutes(15).minusSeconds(1));

        assertThatThrownBy(() -> limite.exigirNoBloqueada(IP))
                .isInstanceOf(DemasiadosIntentosException.class);
    }

    @Test
    void elBloqueoVenceALosQuinceMinutosContadosDesdeElQuintoFallo() {
        fallar(IP, 4);
        reloj.avanzar(Duration.ofMinutes(10));
        limite.registrarFallo(IP);

        reloj.avanzar(Duration.ofMinutes(15));

        assertThatCode(() -> limite.exigirNoBloqueada(IP)).doesNotThrowAnyException();
    }

    @Test
    void pasadoElBloqueoLaIpEmpiezaDeCeroYCuatroFallosNoLaVuelvenABloquear() {
        fallar(IP, 5);
        reloj.avanzar(Duration.ofMinutes(15));

        fallar(IP, 4);

        assertThatCode(() -> limite.exigirNoBloqueada(IP)).doesNotThrowAnyException();
    }

    @Test
    void pasadoElBloqueoCincoFallosNuevosVuelvenABloquearLaIp() {
        fallar(IP, 5);
        reloj.avanzar(Duration.ofMinutes(15));

        fallar(IP, 5);

        assertThatThrownBy(() -> limite.exigirNoBloqueada(IP))
                .isInstanceOf(DemasiadosIntentosException.class);
    }

    @Test
    void unLoginCorrectoBorraLosFallosDeEsaIp() {
        fallar(IP, 4);
        limite.registrarExito(IP);

        fallar(IP, 4);

        assertThatCode(() -> limite.exigirNoBloqueada(IP)).doesNotThrowAnyException();
    }

    @Test
    void despuesDeUnLoginCorrectoHacenFaltaCincoFallosNuevosParaBloquear() {
        fallar(IP, 4);
        limite.registrarExito(IP);

        fallar(IP, 5);

        assertThatThrownBy(() -> limite.exigirNoBloqueada(IP))
                .isInstanceOf(DemasiadosIntentosException.class);
    }

    @Test
    void losFallosDeUnaIpNoBloqueanAOtra() {
        fallar(IP, 5);

        assertThatCode(() -> limite.exigirNoBloqueada(OTRA_IP)).doesNotThrowAnyException();
    }

    @Test
    void losFallosDeDosIpsNoSeSuman() {
        fallar(IP, 3);
        fallar(OTRA_IP, 3);

        assertThatCode(() -> limite.exigirNoBloqueada(IP)).doesNotThrowAnyException();
        assertThatCode(() -> limite.exigirNoBloqueada(OTRA_IP)).doesNotThrowAnyException();
    }

    @Test
    void unLoginCorrectoDeOtraIpNoDesbloqueaLaBloqueada() {
        fallar(IP, 5);

        limite.registrarExito(OTRA_IP);

        assertThatThrownBy(() -> limite.exigirNoBloqueada(IP))
                .isInstanceOf(DemasiadosIntentosException.class);
    }

    @Test
    void laCantidadDeIntentosYLaDuracionDelBloqueoSonConfigurables() {
        LimiteDeIntentosServiceImpl limiteEstricto =
                new LimiteDeIntentosServiceImpl(reloj, 3, Duration.ofMinutes(2));

        limiteEstricto.registrarFallo(IP);
        limiteEstricto.registrarFallo(IP);
        limiteEstricto.registrarFallo(IP);

        assertThatThrownBy(() -> limiteEstricto.exigirNoBloqueada(IP))
                .isInstanceOf(DemasiadosIntentosException.class);
        reloj.avanzar(Duration.ofMinutes(2));
        assertThatCode(() -> limiteEstricto.exigirNoBloqueada(IP)).doesNotThrowAnyException();
    }
}
