package com.catalogo.api.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.catalogo.api.domain.LineaDePedido;
import com.catalogo.api.domain.Pedido;
import com.catalogo.api.enumeration.EstadoDePedido;
import com.catalogo.api.enumeration.FormaDeEntrega;
import com.catalogo.api.service.aviso.impl.AvisoServiceImpl;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class ConfiguracionDePedidosTest {

    private static final int PENDIENTES_MAXIMOS = 100;

    private final AtomicInteger recibidos = new AtomicInteger();
    private final CountDownLatch soltarTelegram = new CountDownLatch(1);
    private HttpServer telegram;
    private ExecutorService ejecutor;
    private ListAppender<ILoggingEvent> registro;

    @BeforeEach
    void setUp() throws IOException {
        telegram = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        telegram.createContext("/", intercambio -> {
            intercambio.getRequestBody().readAllBytes();
            if (recibidos.incrementAndGet() == 1) {
                try {
                    soltarTelegram.await(20, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            intercambio.sendResponseHeaders(200, -1);
            intercambio.close();
        });
        telegram.start();
        ejecutor = new ConfiguracionDePedidos().ejecutorDeAvisos();
        registro = new ListAppender<>();
        registro.start();
        raiz().addAppender(registro);
    }

    @AfterEach
    void tearDown() {
        raiz().detachAppender(registro);
        soltarTelegram.countDown();
        ejecutor.shutdownNow();
        telegram.stop(0);
    }

    private static Logger raiz() {
        return (Logger) LoggerFactory.getLogger("com.catalogo.api");
    }

    @Test
    void laColaDeAvisosAdmiteCienPendientesYDescartaLosQueSobranDejandoloEnElLog() throws Exception {
        AvisoServiceImpl avisos = new AvisoServiceImpl(
                "http://127.0.0.1:" + telegram.getAddress().getPort(), "token", "chat-1", "https://panel.test", ejecutor);
        avisos.pedidoNuevo(pedido(1L));
        esperarHasta(() -> recibidos.get() == 1);

        for (long numero = 2; numero <= PENDIENTES_MAXIMOS + 6; numero++) {
            long esteNumero = numero;
            assertThatCode(() -> avisos.pedidoNuevo(pedido(esteNumero))).doesNotThrowAnyException();
        }
        soltarTelegram.countDown();
        esperarHasta(() -> recibidos.get() >= PENDIENTES_MAXIMOS + 1);
        esperarQueSeQuieteTelegram();

        assertThat(recibidos.get()).isEqualTo(PENDIENTES_MAXIMOS + 1);
        assertThat(registro.list).anySatisfy(evento ->
                assertThat(evento.getLevel().isGreaterOrEqual(Level.WARN)).isTrue());
    }

    private void esperarQueSeQuieteTelegram() throws InterruptedException {
        int antes;
        do {
            antes = recibidos.get();
            Thread.sleep(500);
        } while (recibidos.get() != antes);
    }

    private static void esperarHasta(BooleanSupplier condicion) throws InterruptedException {
        Instant limite = Instant.now().plus(Duration.ofSeconds(20));
        while (!condicion.getAsBoolean() && Instant.now().isBefore(limite)) {
            Thread.sleep(20);
        }
    }

    private static Pedido pedido(long numero) {
        Pedido pedido = Pedido.builder()
                .numero(numero)
                .idPublico("id-publico-" + numero)
                .nombreDelCliente("Valentina")
                .telefono("5493624123456")
                .formaDeEntrega(FormaDeEntrega.RETIRO)
                .estado(EstadoDePedido.NUEVO)
                .costoDeEnvio(BigDecimal.ZERO)
                .total(new BigDecimal("5500"))
                .build();
        pedido.agregarLinea(LineaDePedido.builder()
                .productoId(1L)
                .nombre("Cuaderno")
                .precioUnitario(new BigDecimal("5500"))
                .cantidad(1)
                .build());
        return pedido;
    }
}
