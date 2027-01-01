package com.catalogo.api.service.pedido.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.catalogo.api.exception.DemasiadosIntentosException;
import com.catalogo.api.fixture.RelojDePrueba;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class LimiteDePedidosServiceImplTest {

    private static final String IP = "203.0.113.7";
    private static final String OTRA_IP = "198.51.100.23";

    private RelojDePrueba reloj;
    private LimiteDePedidosServiceImpl limite;

    @BeforeEach
    void setUp() {
        reloj = new RelojDePrueba(Instant.parse("2026-12-01T12:00:00Z"));
        limite = new LimiteDePedidosServiceImpl(reloj);
    }

    private void registrar(String ip, int veces) {
        for (int i = 0; i < veces; i++) {
            limite.registrar(ip);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Deque<Instant>> pedidosPorIp() {
        return (Map<String, Deque<Instant>>) ReflectionTestUtils.getField(limite, "pedidosPorIp");
    }

    private void llenarHastaElTope() {
        for (int i = 0; i < 10_000; i++) {
            limite.registrar("10.0." + i / 256 + "." + i % 256);
        }
    }

    @Test
    void masDeDiezMilIpsEnUnaHoraDejanElMapaEnElTope() {
        llenarHastaElTope();
        limite.registrar(IP);
        limite.registrar(OTRA_IP);

        assertThat(pedidosPorIp().size()).isEqualTo(10_000);
    }

    @Test
    void conElMapaLlenoNoRevisaTodasLasVentanasEnCadaPedido() {
        llenarHastaElTope();
        var ventanas = pedidosPorIp();
        int[] revisiones = {0};
        ventanas.replaceAll((ip, pedidos) -> new ArrayDeque<>(pedidos) {
            @Override
            public boolean isEmpty() {
                revisiones[0]++;
                return super.isEmpty();
            }

            @Override
            public Instant peekFirst() {
                revisiones[0]++;
                return super.peekFirst();
            }

            @Override
            public int size() {
                revisiones[0]++;
                return super.size();
            }
        });

        limite.registrar(IP);
        limite.registrar(OTRA_IP);

        assertThat(revisiones[0]).isLessThan(2 * 10_000);
    }

    @Test
    void conElMapaLlenoUnaIpNuevaPuedePedirIgual() {
        llenarHastaElTope();

        assertThatCode(() -> registrar(IP, 5)).doesNotThrowAnyException();
        assertThatThrownBy(() -> limite.registrar(IP)).isInstanceOf(DemasiadosIntentosException.class);
    }

    @Test
    void cincoPedidosDeLaMismaIpEnUnaHoraPasan() {
        assertThatCode(() -> registrar(IP, 5)).doesNotThrowAnyException();
    }

    @Test
    void elSextoPedidoDeLaMismaIpEnUnaHoraSeRechazaConDemasiadosIntentos() {
        registrar(IP, 5);

        assertThatThrownBy(() -> limite.registrar(IP)).isInstanceOf(DemasiadosIntentosException.class);
    }

    @Test
    void elSextoPedidoSeRechazaAunqueFalteUnSegundoParaLaHoraDelPrimero() {
        registrar(IP, 5);
        reloj.avanzar(Duration.ofHours(1).minusSeconds(1));

        assertThatThrownBy(() -> limite.registrar(IP)).isInstanceOf(DemasiadosIntentosException.class);
    }

    @Test
    void pasadaUnaHoraDelPrimeroSePuedeVolverAPedir() {
        registrar(IP, 5);
        reloj.avanzar(Duration.ofHours(1).plusSeconds(1));

        assertThatCode(() -> limite.registrar(IP)).doesNotThrowAnyException();
    }

    @Test
    void laVentanaEsDeslizanteYSoloLiberaLosPedidosQueSalieronDeLaUltimaHora() {
        limite.registrar(IP);
        reloj.avanzar(Duration.ofMinutes(30));
        registrar(IP, 4);
        reloj.avanzar(Duration.ofMinutes(30).plusSeconds(1));

        assertThatCode(() -> limite.registrar(IP)).doesNotThrowAnyException();
        assertThatThrownBy(() -> limite.registrar(IP)).isInstanceOf(DemasiadosIntentosException.class);
    }

    @Test
    void unIntentoRechazadoNoCuentaParaLaVentana() {
        registrar(IP, 5);
        reloj.avanzar(Duration.ofMinutes(59));
        assertThatThrownBy(() -> limite.registrar(IP)).isInstanceOf(DemasiadosIntentosException.class);
        assertThatThrownBy(() -> limite.registrar(IP)).isInstanceOf(DemasiadosIntentosException.class);

        reloj.avanzar(Duration.ofMinutes(1).plusSeconds(1));

        assertThatCode(() -> registrar(IP, 5)).doesNotThrowAnyException();
    }

    @Test
    void losPedidosDeUnaIpNoLimitanAOtra() {
        registrar(IP, 5);

        assertThatCode(() -> registrar(OTRA_IP, 5)).doesNotThrowAnyException();
    }
}
