package com.catalogo.api.service.adminAuth.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.catalogo.api.fixture.RelojDePrueba;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LimiteDeIntentosServiceImplTest {

    private static final String IP = "203.0.113.7";
    private static final String OTRA_IP = "198.51.100.23";
    private static final int INTENTOS_MAXIMOS = 5;
    private static final Duration BLOQUEO = Duration.ofMinutes(15);
    private static final int TOPE_DE_IPS = 10_000;

    private RelojDePrueba reloj;
    private LimiteDeIntentosServiceImpl limite;

    @BeforeEach
    void setUp() {
        reloj = new RelojDePrueba(Instant.parse("2026-12-01T12:00:00Z"));
        limite = new LimiteDeIntentosServiceImpl(reloj, INTENTOS_MAXIMOS, BLOQUEO);
    }

    private void fallar(String ip, int veces) {
        for (int i = 0; i < veces; i++) {
            assertThat(limite.reservarIntento(ip)).as("reserva %d de %s", i + 1, ip).isTrue();
        }
    }

    @Test
    void unaIpSinIntentosPuedeReservarUno() {
        assertThat(limite.reservarIntento(IP)).isTrue();
    }

    @Test
    void conCuatroIntentosReservadosTodaviaSePuedeReservarElQuinto() {
        fallar(IP, 4);

        assertThat(limite.reservarIntento(IP)).isTrue();
    }

    @Test
    void conElMaximoDeIntentosReservadosLaIpQuedaBloqueada() {
        fallar(IP, 5);

        assertThat(limite.reservarIntento(IP)).isFalse();
    }

    @Test
    void losIntentosQueNoLleganAlMaximoSeOlvidanALosQuinceMinutosDelPrimero() {
        fallar(IP, 4);
        reloj.avanzar(BLOQUEO);
        fallar(IP, 4);

        assertThat(limite.reservarIntento(IP)).isTrue();
    }

    @Test
    void losIntentosDentroDeLosQuinceMinutosDelPrimeroSiguenSumando() {
        fallar(IP, 4);
        reloj.avanzar(BLOQUEO.minusSeconds(1));
        fallar(IP, 1);

        assertThat(limite.reservarIntento(IP)).isFalse();
    }

    @Test
    void elBloqueoSigueVigenteUnSegundoAntesDeLosQuinceMinutosDelQuintoIntento() {
        fallar(IP, 4);
        reloj.avanzar(Duration.ofMinutes(10));
        fallar(IP, 1);

        reloj.avanzar(Duration.ofMinutes(15).minusSeconds(1));

        assertThat(limite.reservarIntento(IP)).isFalse();
    }

    @Test
    void elBloqueoVenceALosQuinceMinutosContadosDesdeElQuintoIntento() {
        fallar(IP, 4);
        reloj.avanzar(Duration.ofMinutes(10));
        fallar(IP, 1);

        reloj.avanzar(Duration.ofMinutes(15));

        assertThat(limite.reservarIntento(IP)).isTrue();
    }

    @Test
    void pasadoElBloqueoLaIpEmpiezaDeCeroYCuatroIntentosNoLaVuelvenABloquear() {
        fallar(IP, 5);
        reloj.avanzar(Duration.ofMinutes(15));

        fallar(IP, 4);

        assertThat(limite.reservarIntento(IP)).isTrue();
    }

    @Test
    void pasadoElBloqueoCincoIntentosNuevosVuelvenABloquearLaIp() {
        fallar(IP, 5);
        reloj.avanzar(Duration.ofMinutes(15));

        fallar(IP, 5);

        assertThat(limite.reservarIntento(IP)).isFalse();
    }

    @Test
    void cancelarUnaReservaNoLevantaNiProlongaElBloqueo() {
        fallar(IP, INTENTOS_MAXIMOS - 1);
        reloj.avanzar(Duration.ofMinutes(10));
        fallar(IP, 1);
        reloj.avanzar(Duration.ofMinutes(5));

        limite.cancelarReserva(IP);

        assertThat(limite.reservarIntento(IP)).isFalse();
        reloj.avanzar(Duration.ofMinutes(10));
        assertThat(limite.reservarIntento(IP)).isTrue();
    }

    @Test
    void cancelarUnaDeDosReservasConservaExactamenteUnIntento() {
        limite = new LimiteDeIntentosServiceImpl(reloj, 3, BLOQUEO);
        fallar(IP, 2);

        limite.cancelarReserva(IP);

        fallar(IP, 2);
        assertThat(limite.reservarIntento(IP)).isFalse();
    }

    @Test
    void cancelarUnaReservaConLaVentanaVencidaDejaElCupoCompleto() {
        fallar(IP, INTENTOS_MAXIMOS - 1);
        reloj.avanzar(BLOQUEO);

        limite.cancelarReserva(IP);

        fallar(IP, INTENTOS_MAXIMOS);
        assertThat(limite.reservarIntento(IP)).isFalse();
    }

    @Test
    void liberarIntentoBorraTodosLosIntentosAcumulados() {
        fallar(IP, INTENTOS_MAXIMOS - 1);

        limite.liberarIntento(IP);

        fallar(IP, INTENTOS_MAXIMOS - 1);
        assertThat(limite.reservarIntento(IP)).isTrue();
    }

    @Test
    void unIntentoLiberadoNoCuentaParaElMaximo() {
        fallar(IP, 1);
        limite.liberarIntento(IP);

        fallar(IP, 5);

        assertThat(limite.reservarIntento(IP)).isFalse();
    }

    @Test
    void liberarElIntentoDeOtraIpNoDesbloqueaLaBloqueada() {
        fallar(IP, 5);

        limite.liberarIntento(OTRA_IP);

        assertThat(limite.reservarIntento(IP)).isFalse();
    }

    @Test
    void losIntentosDeUnaIpNoBloqueanAOtra() {
        fallar(IP, 5);

        assertThat(limite.reservarIntento(OTRA_IP)).isTrue();
    }

    @Test
    void losIntentosDeDosIpsNoSeSuman() {
        fallar(IP, 3);
        fallar(OTRA_IP, 3);

        assertThat(limite.reservarIntento(IP)).isTrue();
        assertThat(limite.reservarIntento(OTRA_IP)).isTrue();
    }

    @Test
    void laCantidadDeIntentosYLaDuracionDelBloqueoSonConfigurables() {
        LimiteDeIntentosServiceImpl limiteEstricto =
                new LimiteDeIntentosServiceImpl(reloj, 3, Duration.ofMinutes(2));

        limiteEstricto.reservarIntento(IP);
        limiteEstricto.reservarIntento(IP);
        limiteEstricto.reservarIntento(IP);

        assertThat(limiteEstricto.reservarIntento(IP)).isFalse();
        reloj.avanzar(Duration.ofMinutes(2));
        assertThat(limiteEstricto.reservarIntento(IP)).isTrue();
    }

    @Test
    void conMuchosIntentosEnParaleloDeLaMismaIpComoMuchoSeReservaElMaximo() throws Exception {
        int hilos = 64;
        ExecutorService ejecutor = Executors.newFixedThreadPool(hilos);
        CountDownLatch largada = new CountDownLatch(1);
        try {
            List<Future<Boolean>> reservas = new ArrayList<>();
            for (int i = 0; i < hilos; i++) {
                reservas.add(ejecutor.submit(() -> {
                    largada.await();
                    return limite.reservarIntento(IP);
                }));
            }
            largada.countDown();

            int concedidas = 0;
            for (Future<Boolean> reserva : reservas) {
                if (reserva.get(10, TimeUnit.SECONDS)) {
                    concedidas++;
                }
            }

            assertThat(concedidas).isEqualTo(INTENTOS_MAXIMOS);
        } finally {
            ejecutor.shutdownNow();
        }
    }

    @Test
    void conElMapaLlenoDeIpsBloqueadasUnaIpNuevaPuedeIntentarYSeOlvidaLaMasVieja() {
        for (int i = 0; i < TOPE_DE_IPS; i++) {
            fallar(ip(i), INTENTOS_MAXIMOS);
            reloj.avanzar(Duration.ofMillis(1));
        }

        assertThat(limite.reservarIntento(OTRA_IP)).as("la IP nueva puede intentar").isTrue();
        assertThat(limite.reservarIntento(ip(1))).as("la segunda más vieja sigue bloqueada").isFalse();
        assertThat(limite.reservarIntento(ip(TOPE_DE_IPS - 1))).as("la más nueva sigue bloqueada").isFalse();
        assertThat(limite.reservarIntento(ip(0))).as("la más vieja se desalojó").isTrue();
    }

    private static String ip(int numero) {
        return "10." + (numero / 65_536) + "." + (numero / 256 % 256) + "." + (numero % 256);
    }
}
