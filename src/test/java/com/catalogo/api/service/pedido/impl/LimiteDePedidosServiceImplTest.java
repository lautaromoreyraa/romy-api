package com.catalogo.api.service.pedido.impl;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.catalogo.api.exception.DemasiadosIntentosException;
import com.catalogo.api.fixture.RelojDePrueba;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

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
