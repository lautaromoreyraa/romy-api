package com.catalogo.api.service.aviso.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.catalogo.api.domain.LineaDePedido;
import com.catalogo.api.domain.Pedido;
import com.catalogo.api.enumeration.EstadoDePedido;
import com.catalogo.api.enumeration.FormaDeEntrega;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class AvisoServiceImplTest {

    private final List<String> rutas = new CopyOnWriteArrayList<>();
    private final List<String> cuerpos = new CopyOnWriteArrayList<>();
    private final Executor enElMismoHilo = Runnable::run;
    private HttpServer servidor;
    private int estado;
    private String api;

    @BeforeEach
    void setUp() throws IOException {
        estado = 200;
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", intercambio -> {
            rutas.add(intercambio.getRequestURI().getPath());
            cuerpos.add(URLDecoder.decode(
                    new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8), StandardCharsets.UTF_8));
            intercambio.sendResponseHeaders(estado, -1);
            intercambio.close();
        });
        servidor.start();
        api = "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    @AfterEach
    void tearDown() {
        servidor.stop(0);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void elPedidoNuevoSeAvisaAlChatDeLaLibreriaSinDatosDelCliente() {
        servicio("token", "chat-1").pedidoNuevo(pedido());

        assertThat(rutas).containsExactly("/bottoken/sendMessage");
        assertThat(cuerpos.getFirst()).contains("chat_id=chat-1", "Pedido nuevo #7", "Valentina · envío a domicilio",
                "Ver y confirmar: https://panel.test/admin/pedidos/7");
        assertThat(cuerpos.getFirst()).doesNotContain("5493624123456", "Sarmiento", "timbre");
    }

    @Test
    void elAvisoDePedidoNuevoSeEnviaSinVistaPreviaDeEnlaces() {
        servicio("token", "chat-1").pedidoNuevo(pedido());

        assertThat(cuerpos.getFirst()).satisfiesAnyOf(
                cuerpo -> assertThat(cuerpo).contains("disable_web_page_preview=true"),
                cuerpo -> assertThat(cuerpo.replace(" ", "")).contains("link_preview_options={\"is_disabled\":true}"));
    }

    @Test
    void elAvisoDePedidoPagadoSeEnviaSinVistaPreviaDeEnlaces() {
        servicio("token", "chat-1").pedidoPagado(pedido());

        assertThat(cuerpos.getFirst()).satisfiesAnyOf(
                cuerpo -> assertThat(cuerpo).contains("disable_web_page_preview=true"),
                cuerpo -> assertThat(cuerpo.replace(" ", "")).contains("link_preview_options={\"is_disabled\":true}"));
    }

    @Test
    void sinTokenNoAvisaNiRompe() {
        assertThatCode(() -> servicio("", "chat-1").pedidoNuevo(pedido())).doesNotThrowAnyException();

        assertThat(rutas).isEmpty();
    }

    @Test
    void sinChatNoAvisaNiRompe() {
        assertThatCode(() -> servicio("token", " ").pedidoPagado(pedido())).doesNotThrowAnyException();

        assertThat(rutas).isEmpty();
    }

    @Test
    void siTelegramFallaNoRompeElPedido() {
        estado = 500;

        assertThatCode(() -> servicio("token", "chat-1").pedidoNuevo(pedido())).doesNotThrowAnyException();
        assertThat(rutas).hasSize(1);
    }

    @Test
    void elPedidoPagadoSeAvisaConLineasTotalEntregaYEnlaceSinDatosDelCliente() {
        servicio("token", "chat-1").pedidoPagado(pedido());

        assertThat(cuerpos.getFirst()).contains("Pedido #7 pagado", "Valentina · envío a domicilio",
                "2 x Cuaderno: $ 11.000", "Total: $ 11.000", "Ver el pedido: https://panel.test/admin/pedidos/7");
        assertThat(cuerpos.getFirst()).doesNotContain("5493624123456", "Sarmiento", "timbre");
    }

    @Test
    void elPagoQueNoCoincideSeAvisaConElPagoYElPedido() {
        servicio("token", "chat-1").pagoQueNoCoincide("987", 7L);

        assertThat(cuerpos.getFirst()).contains("987", "#7");
    }

    @Test
    void siTelegramNoRespondeNoRompeElPedido() {
        servidor.stop(0);

        assertThatCode(() -> servicio("token", "chat-1").pedidoNuevo(pedido())).doesNotThrowAnyException();
    }

    @Test
    void dentroDeUnaTransaccionAvisaRecienDespuesDelCommit() {
        TransactionSynchronizationManager.initSynchronization();

        servicio("token", "chat-1").pedidoNuevo(pedido());
        assertThat(rutas).isEmpty();

        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        assertThat(rutas).hasSize(1);
    }

    @Test
    void siLaTransaccionSeDeshaceNoAvisa() {
        TransactionSynchronizationManager.initSynchronization();

        servicio("token", "chat-1").pedidoNuevo(pedido());
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(sincronizacion -> sincronizacion.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

        assertThat(rutas).isEmpty();
    }

    private AvisoServiceImpl servicio(String token, String chat) {
        return new AvisoServiceImpl(api, token, chat, "https://panel.test", enElMismoHilo);
    }

    private static Pedido pedido() {
        Pedido pedido = Pedido.builder()
                .numero(7L)
                .idPublico("id-publico-7")
                .nombreDelCliente("Valentina")
                .telefono("5493624123456")
                .formaDeEntrega(FormaDeEntrega.ENVIO)
                .direccion("Av. Sarmiento 1234")
                .nota("Tocar timbre")
                .estado(EstadoDePedido.NUEVO)
                .costoDeEnvio(BigDecimal.ZERO)
                .total(new BigDecimal("11000"))
                .build();
        pedido.agregarLinea(LineaDePedido.builder()
                .productoId(1L)
                .nombre("Cuaderno")
                .precioUnitario(new BigDecimal("5500"))
                .cantidad(2)
                .build());
        return pedido;
    }
}
