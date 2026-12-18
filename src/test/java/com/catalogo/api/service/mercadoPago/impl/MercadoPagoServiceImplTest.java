package com.catalogo.api.service.mercadoPago.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.catalogo.api.domain.LineaDePedido;
import com.catalogo.api.domain.Pedido;
import com.catalogo.api.enumeration.EstadoDePedido;
import com.catalogo.api.enumeration.FormaDeEntrega;
import com.catalogo.api.exception.MercadoPagoException;
import com.catalogo.api.service.mercadoPago.PagoConsultado;
import com.catalogo.api.service.mercadoPago.PreferenciaDePago;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class MercadoPagoServiceImplTest {

    private record Recibido(String metodo, String ruta, String autorizacion, String idempotencia, String cuerpo) {
    }

    private final ObjectMapper json = JsonMapper.builder().build();
    private final List<Recibido> recibidos = new CopyOnWriteArrayList<>();
    private HttpServer servidor;
    private int estado;
    private String respuesta;
    private MercadoPagoServiceImpl servicio;

    @BeforeEach
    void setUp() throws IOException {
        estado = 201;
        respuesta = "{\"id\":\"pref-1\",\"init_point\":\"https://mp.test/pagar/pref-1\"}";
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", intercambio -> {
            recibidos.add(new Recibido(
                    intercambio.getRequestMethod(),
                    intercambio.getRequestURI().getPath(),
                    intercambio.getRequestHeaders().getFirst("Authorization"),
                    intercambio.getRequestHeaders().getFirst("X-Idempotency-Key"),
                    new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
            byte[] cuerpo = respuesta.getBytes(StandardCharsets.UTF_8);
            intercambio.sendResponseHeaders(estado, cuerpo.length);
            try (OutputStream salida = intercambio.getResponseBody()) {
                salida.write(cuerpo);
            }
        });
        servidor.start();
        servicio = new MercadoPagoServiceImpl(
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                "token-de-prueba",
                "secreto-del-webhook",
                "https://sitio.test/",
                "https://api.test",
                json);
    }

    @AfterEach
    void tearDown() {
        servidor.stop(0);
    }

    @Test
    void sinTokenNoEstaConfigurado() {
        assertThat(new MercadoPagoServiceImpl("http://x", " ", "secreto", "s", "a", json).configurado()).isFalse();
        assertThat(new MercadoPagoServiceImpl("http://x", "token", " ", "s", "a", json).configurado()).isFalse();
        assertThat(servicio.configurado()).isTrue();
    }

    @Test
    void laPreferenciaLlevaLosPreciosDelPedidoYDevuelveElLink() {
        PreferenciaDePago preferencia = servicio.crearPreferencia(pedido(new BigDecimal("1500")));

        assertThat(preferencia).isEqualTo(new PreferenciaDePago("pref-1", "https://mp.test/pagar/pref-1"));
        Recibido recibido = recibidos.getFirst();
        assertThat(recibido.metodo()).isEqualTo("POST");
        assertThat(recibido.ruta()).isEqualTo("/checkout/preferences");
        assertThat(recibido.autorizacion()).isEqualTo("Bearer token-de-prueba");
        assertThat(recibido.idempotencia()).isEqualTo("id-publico-7");
        JsonNode cuerpo = json.readTree(recibido.cuerpo());
        JsonNode items = cuerpo.get("items");
        assertThat(items).hasSize(2);
        assertThat(items.get(0).get("title").asString()).isEqualTo("Cuaderno (Tapa dura)");
        assertThat(items.get(0).get("quantity").asInt()).isEqualTo(2);
        assertThat(items.get(0).get("unit_price").decimalValue()).isEqualByComparingTo("5500");
        assertThat(items.get(0).get("currency_id").asString()).isEqualTo("ARS");
        assertThat(items.get(1).get("title").asString()).isEqualTo("Envío");
        assertThat(items.get(1).get("unit_price").decimalValue()).isEqualByComparingTo("1500");
    }

    @Test
    void laPreferenciaVenceAlMismoTiempoQueElPedidoYNoAdmiteEfectivo() {
        servicio.crearPreferencia(pedido(BigDecimal.ZERO));

        JsonNode cuerpo = json.readTree(recibidos.getFirst().cuerpo());
        assertThat(cuerpo.get("external_reference").asString()).isEqualTo("id-publico-7");
        assertThat(cuerpo.get("expires").asBoolean()).isTrue();
        assertThat(Instant.from(java.time.OffsetDateTime.parse(cuerpo.get("expiration_date_to").asString())))
                .isEqualTo(Instant.parse("2026-12-03T15:00:00Z"));
        List<String> excluidos = new ArrayList<>();
        cuerpo.get("payment_methods").get("excluded_payment_types").forEach(tipo -> excluidos.add(tipo.get("id").asString()));
        assertThat(excluidos).containsExactlyInAnyOrder("ticket", "atm");
    }

    @Test
    void laPreferenciaAvisaAlWebhookYVuelveALaPaginaDelPedido() {
        servicio.crearPreferencia(pedido(BigDecimal.ZERO));

        JsonNode cuerpo = json.readTree(recibidos.getFirst().cuerpo());
        assertThat(cuerpo.get("notification_url").asString()).isEqualTo("https://api.test/api/webhooks/mercadopago");
        for (String vuelta : List.of("success", "failure", "pending")) {
            assertThat(cuerpo.get("back_urls").get(vuelta).asString()).isEqualTo("https://sitio.test/pedido/id-publico-7");
        }
        assertThat(cuerpo.get("auto_return").asString()).isEqualTo("approved");
    }

    @Test
    void sinCostoDeEnvioNoAgregaElItemDeEnvio() {
        servicio.crearPreferencia(pedido(BigDecimal.ZERO));

        assertThat(json.readTree(recibidos.getFirst().cuerpo()).get("items")).hasSize(1);
    }

    @Test
    void siMercadoPagoRechazaLaPreferenciaLanzaUnErrorDeMercadoPago() {
        estado = 400;
        respuesta = "{\"message\":\"invalid\"}";

        assertThatThrownBy(() -> servicio.crearPreferencia(pedido(BigDecimal.ZERO))).isInstanceOf(MercadoPagoException.class);
    }

    @Test
    void consultarUnPagoDevuelveSuEstadoMontoYReferencia() {
        estado = 200;
        respuesta = """
                {"id":123,"status":"approved","currency_id":"ARS","transaction_amount":7000.5,"external_reference":"id-publico-7"}""";

        Optional<PagoConsultado> pago = servicio.consultarPago("123");

        assertThat(recibidos.getFirst().ruta()).isEqualTo("/v1/payments/123");
        assertThat(recibidos.getFirst().autorizacion()).isEqualTo("Bearer token-de-prueba");
        assertThat(pago).hasValueSatisfying(p -> {
            assertThat(p.id()).isEqualTo("123");
            assertThat(p.estado()).isEqualTo("approved");
            assertThat(p.moneda()).isEqualTo("ARS");
            assertThat(p.monto()).isEqualByComparingTo("7000.5");
            assertThat(p.referenciaExterna()).isEqualTo("id-publico-7");
        });
    }

    @Test
    void siMercadoPagoFallaAlConsultarUnPagoLanzaParaQueReintenteElAviso() {
        estado = 503;
        respuesta = "{}";

        assertThatThrownBy(() -> servicio.consultarPago("123")).isInstanceOf(MercadoPagoException.class);
    }

    @Test
    void unaPreferenciaSinLinkDePagoEsUnErrorDeMercadoPago() {
        respuesta = "{\"id\":\"pref-1\"}";

        assertThatThrownBy(() -> servicio.crearPreferencia(pedido(BigDecimal.ZERO))).isInstanceOf(MercadoPagoException.class);
    }

    @Test
    void unPagoQueMercadoPagoNoEncuentraEsVacio() {
        estado = 404;
        respuesta = "{}";

        assertThat(servicio.consultarPago("123")).isEmpty();
    }

    @Test
    void unIdDePagoQueNoEsNumericoNiSiquieraSeConsulta() {
        assertThat(servicio.consultarPago("../users/me")).isEmpty();
        assertThat(servicio.consultarPago(null)).isEmpty();
        assertThat(recibidos).isEmpty();
    }

    private static Pedido pedido(BigDecimal costoDeEnvio) {
        Pedido pedido = Pedido.builder()
                .numero(7L)
                .idPublico("id-publico-7")
                .nombreDelCliente("Valentina")
                .telefono("5493624123456")
                .formaDeEntrega(costoDeEnvio.signum() > 0 ? FormaDeEntrega.ENVIO : FormaDeEntrega.RETIRO)
                .estado(EstadoDePedido.CONFIRMADO)
                .costoDeEnvio(costoDeEnvio)
                .total(new BigDecimal("11000").add(costoDeEnvio))
                .confirmadoEn(Instant.parse("2026-12-02T15:00:00Z"))
                .venceEn(Instant.parse("2026-12-03T15:00:00Z"))
                .build();
        pedido.agregarLinea(LineaDePedido.builder()
                .productoId(1L)
                .nombre("Cuaderno (Tapa dura)")
                .precioUnitario(new BigDecimal("5500"))
                .cantidad(2)
                .build());
        return pedido;
    }
}
