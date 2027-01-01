package com.catalogo.api.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.domain.Category;
import com.catalogo.api.domain.Pedido;
import com.catalogo.api.domain.Product;
import com.catalogo.api.domain.ProductVariant;
import com.catalogo.api.enumeration.EstadoDePedido;
import com.catalogo.api.enumeration.FormaDeEntrega;
import com.catalogo.api.fixture.FixtureDeMysql;
import com.catalogo.api.repository.CategoryRepository;
import com.catalogo.api.repository.PedidoRepository;
import com.catalogo.api.repository.ProductRepository;
import com.catalogo.api.service.verificacionHumana.VerificacionHumanaService;
import com.catalogo.api.service.aviso.AvisoService;
import com.catalogo.api.service.mercadoPago.MercadoPagoService;
import com.catalogo.api.service.mercadoPago.PagoConsultado;
import com.catalogo.api.service.mercadoPago.PreferenciaDePago;
import com.catalogo.api.service.pedido.LimiteDePedidosService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Import(FixtureDeMysql.class)
@SpringBootTest(properties = {
        "app.jwt.secret=integration-test-secret-key-at-least-32-bytes-long",
        "app.jwt.expiration-hours=8",
        "app.admin.username=admin",
        "app.admin.password-hash=$2a$10$1lBUFJewmbH3jPlhO7yFEuCRUTSGxf26k7CByJ4HqBvVA2GVdb/xu",
        "app.mercadopago.webhook-secret=secreto-de-prueba"
})
@AutoConfigureMockMvc
class PedidoIntegrationTest {

    private static final String SECRETO = "secreto-de-prueba";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private VerificacionHumanaService verificacionHumana;

    @MockitoBean
    private LimiteDePedidosService limiteDePedidos;

    @MockitoBean
    private MercadoPagoService mercadoPago;

    @MockitoBean
    private AvisoService avisos;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private PedidoRepository pedidoRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private Product cuaderno;
    private ProductVariant tapaDura;
    private Product agotado;
    private String codigoDelCuaderno;
    private String token;

    @BeforeEach
    void setUp() throws Exception {
        Category categoria = categoryRepository.save(Category.builder()
                .name("Pedidos " + System.nanoTime())
                .displayOrder(0)
                .active(true)
                .build());
        codigoDelCuaderno = "PRV-" + System.nanoTime();
        cuaderno = Product.builder()
                .category(categoria)
                .code(codigoDelCuaderno)
                .name("Cuaderno Rivadavia")
                .price(new BigDecimal("4300.00"))
                .active(true)
                .displayOrder(0)
                .build();
        tapaDura = ProductVariant.builder().product(cuaderno).name("Tapa dura").price(new BigDecimal("1200.00")).active(true).build();
        cuaderno.getVariants().add(tapaDura);
        cuaderno = productRepository.save(cuaderno);
        tapaDura = cuaderno.getVariants().getFirst();
        agotado = productRepository.save(Product.builder()
                .category(categoria)
                .name("Mochila agotada")
                .price(new BigDecimal("20000.00"))
                .active(true)
                .sinStock(true)
                .displayOrder(1)
                .build());
        when(mercadoPago.configurado()).thenReturn(true);
        when(mercadoPago.crearPreferencia(any())).thenReturn(new PreferenciaDePago("pref-1", "https://mp.test/pagar/pref-1"));
        token = obtenerToken();
        org.mockito.Mockito.clearInvocations(verificacionHumana, limiteDePedidos);
    }

    @Test
    void laMigracionV11CreaLasTablasDelPedido() {
        Integer tablas = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM information_schema.TABLES
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME IN ('pedido', 'linea_de_pedido', 'pago_de_mercado_pago')
                """, Integer.class);

        assertThat(tablas).isEqualTo(3);
    }

    @Test
    void elPedidoSeGuardaConLosPreciosDelServidorYElTelefonoNormalizado() throws Exception {
        JsonNode creado = crearPedido("ENVIO", "Av. Sarmiento 1234", 2);

        assertThat(creado.get("total").decimalValue()).isEqualByComparingTo("11000");
        Long numero = creado.get("numero").asLong();
        String telefono = jdbcTemplate.queryForObject("SELECT telefono FROM pedido WHERE numero = ?", String.class, numero);
        assertThat(telefono).isEqualTo("5493624632790");
        String nombre = jdbcTemplate.queryForObject(
                "SELECT nombre FROM linea_de_pedido WHERE pedido_numero = ?", String.class, numero);
        assertThat(nombre).isEqualTo("Cuaderno Rivadavia (Tapa dura)");
        verify(avisos).pedidoNuevo(any());
    }

    @Test
    void unTelefonoQueNoEsCelularArgentinoDa400ConElCampo() throws Exception {
        mockMvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(pedido(
                        "12", "RETIRO", null, cuaderno.getId(), "[]", 1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.telefono").exists());
    }

    @Test
    void unEnvioSinDireccionDa400ConElCampo() throws Exception {
        mockMvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(pedido(
                        "3624632790", "ENVIO", " ", cuaderno.getId(), "[]", 1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.direccion").exists());
    }

    @Test
    void laMigracionV13AgregaLatitudYLongitudComoDecimalDeNueveConSeisNulables() {
        java.util.List<java.util.Map<String, Object>> columnas = jdbcTemplate.queryForList("""
                SELECT COLUMN_NAME, DATA_TYPE, NUMERIC_PRECISION, NUMERIC_SCALE, IS_NULLABLE
                FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pedido' AND COLUMN_NAME IN ('latitud', 'longitud')
                ORDER BY COLUMN_NAME
                """);

        assertThat(columnas).hasSize(2).allSatisfy(columna -> {
            assertThat(columna.get("DATA_TYPE")).isEqualTo("decimal");
            assertThat(((Number) columna.get("NUMERIC_PRECISION")).intValue()).isEqualTo(9);
            assertThat(((Number) columna.get("NUMERIC_SCALE")).intValue()).isEqualTo(6);
            assertThat(columna.get("IS_NULLABLE")).isEqualTo("YES");
        });
    }

    @Test
    void unEnvioGuardaLasCoordenadasYElPanelLasDevuelveSinQueSalganEnLaPaginaPublica() throws Exception {
        JsonNode creado = crearPedidoEn("ENVIO", "Av. Sarmiento 1234", "-27.45134567", "-58.9867");
        long numero = creado.get("numero").asLong();

        java.util.Map<String, Object> fila = jdbcTemplate.queryForMap(
                "SELECT latitud, longitud FROM pedido WHERE numero = ?", numero);
        assertThat((BigDecimal) fila.get("latitud")).isEqualByComparingTo("-27.451346");
        assertThat((BigDecimal) fila.get("longitud")).isEqualByComparingTo("-58.9867");

        JsonNode detalle = leer(mockMvc.perform(get("/api/admin/pedidos/" + numero).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(detalle.get("latitud").decimalValue()).isEqualByComparingTo("-27.451346");
        assertThat(detalle.get("longitud").decimalValue()).isEqualByComparingTo("-58.9867");

        String publico = mockMvc.perform(get("/api/pedidos/" + creado.get("idPublico").asString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.latitud").doesNotExist())
                .andExpect(jsonPath("$.longitud").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        assertThat(publico).doesNotContain("latitud", "longitud", "27.45", "58.98");
        assertThat(creado.has("latitud")).isFalse();
        assertThat(creado.has("longitud")).isFalse();
    }

    @Test
    void unRetiroConCoordenadasLasDejaNulasEnLaBase() throws Exception {
        JsonNode creado = crearPedidoEn("RETIRO", null, "-27.4513", "-58.9867");

        java.util.Map<String, Object> fila = jdbcTemplate.queryForMap(
                "SELECT latitud, longitud FROM pedido WHERE numero = ?", creado.get("numero").asLong());
        assertThat(fila.get("latitud")).isNull();
        assertThat(fila.get("longitud")).isNull();
    }

    @Test
    void unEnvioSinCoordenadasDa400PidiendoElegirLaDireccionDeLaLista() throws Exception {
        Integer antes = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pedido", Integer.class);

        mockMvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(pedidoEn(
                        "3624632790", "ENVIO", "Av. Sarmiento 1234", "null", "null", cuaderno.getId(), "[]", 1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.direccion").value("Elegí tu dirección de la lista de sugerencias."));

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pedido", Integer.class)).isEqualTo(antes);
    }

    @Test
    void unEnvioFueraDelGranResistenciaDa400ConElCampoDireccion() throws Exception {
        Integer antes = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pedido", Integer.class);

        mockMvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(pedidoEn(
                        "3624632790", "ENVIO", "Junín 1000, Corrientes", "-27.4692", "-58.8306", cuaderno.getId(), "[]", 1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.direccion").value("Por ahora sólo enviamos dentro del Gran Resistencia."));

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pedido", Integer.class)).isEqualTo(antes);
    }

    @Test
    void unEnvioConCoordenadasNaNDa400YNoGuarda() throws Exception {
        Integer antes = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pedido", Integer.class);

        mockMvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(pedidoEn(
                        "3624632790", "ENVIO", "Av. Sarmiento 1234", "\"NaN\"", "\"NaN\"", cuaderno.getId(), "[]", 1)))
                .andExpect(status().isBadRequest());

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pedido", Integer.class)).isEqualTo(antes);
    }

    @Test
    void unEnvioConCoordenadasInfinitasDa400YNoGuarda() throws Exception {
        Integer antes = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pedido", Integer.class);

        mockMvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(pedidoEn(
                        "3624632790", "ENVIO", "Av. Sarmiento 1234", "\"Infinity\"", "\"-Infinity\"", cuaderno.getId(), "[]", 1)))
                .andExpect(status().isBadRequest());

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pedido", Integer.class)).isEqualTo(antes);
    }

    @Test
    void unProductoSinStockNoSePuedePedir() throws Exception {
        mockMvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(pedido(
                        "3624632790", "RETIRO", null, agotado.getId(), "[]", 1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("sin stock")));
    }

    @Test
    void laPaginaPublicaDelPedidoNoMuestraDatosDelCliente() throws Exception {
        JsonNode creado = crearPedido("ENVIO", "Av. Sarmiento 1234", 1);

        String cuerpo = mockMvc.perform(get("/api/pedidos/" + creado.get("idPublico").asString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("NUEVO"))
                .andExpect(jsonPath("$.linkDePago").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        assertThat(cuerpo).doesNotContain("Valentina", "362", "Sarmiento", "timbre");
    }

    @Test
    void siFallaLaVerificacionHumanaDa403YNoGuardaNada() throws Exception {
        org.mockito.Mockito.doThrow(new com.catalogo.api.exception.VerificacionHumanaException())
                .when(verificacionHumana).verificar(any(), any(), any());
        Integer antes = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pedido", Integer.class);

        mockMvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(pedido(
                        "3624632790", "RETIRO", null, cuaderno.getId(), "[]", 1)))
                .andExpect(status().isForbidden());

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pedido", Integer.class)).isEqualTo(antes);
    }

    @Test
    void pasadoElLimiteDePedidosDa429() throws Exception {
        org.mockito.Mockito.doThrow(new com.catalogo.api.exception.DemasiadosIntentosException("Muchos pedidos"))
                .when(limiteDePedidos).registrar(any());

        mockMvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(pedido(
                        "3624632790", "RETIRO", null, cuaderno.getId(), "[]", 1)))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void elLimiteSeCuentaConLaIpDeCloudflareYAntesDeTurnstile() throws Exception {
        org.mockito.Mockito.doThrow(new com.catalogo.api.exception.DemasiadosIntentosException("Muchos pedidos"))
                .when(limiteDePedidos).registrar(any());
        Integer antes = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pedido", Integer.class);

        mockMvc.perform(post("/api/pedidos")
                        .header("CF-Connecting-IP", "203.0.113.9")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pedido("3624632790", "RETIRO", null, cuaderno.getId(), "[]", 1)))
                .andExpect(status().isTooManyRequests());

        verify(limiteDePedidos).registrar("203.0.113.9");
        org.mockito.Mockito.verifyNoInteractions(verificacionHumana);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pedido", Integer.class)).isEqualTo(antes);
    }

    @org.junit.jupiter.params.ParameterizedTest(name = "{0}")
    @org.junit.jupiter.params.provider.CsvSource(delimiter = '|', value = {
            "nombre de una letra|nombre|{\"turnstileToken\":\"t\",\"nombre\":\"V\",\"telefono\":\"3624632790\",\"formaDeEntrega\":\"RETIRO\",\"lineas\":[{\"productoId\":1,\"cantidad\":1}]}",
            "sin forma de entrega|formaDeEntrega|{\"turnstileToken\":\"t\",\"nombre\":\"Valentina\",\"telefono\":\"3624632790\",\"lineas\":[{\"productoId\":1,\"cantidad\":1}]}",
            "sin líneas|lineas|{\"turnstileToken\":\"t\",\"nombre\":\"Valentina\",\"telefono\":\"3624632790\",\"formaDeEntrega\":\"RETIRO\",\"lineas\":[]}",
            "cantidad cero|lineas[0].cantidad|{\"turnstileToken\":\"t\",\"nombre\":\"Valentina\",\"telefono\":\"3624632790\",\"formaDeEntrega\":\"RETIRO\",\"lineas\":[{\"productoId\":1,\"cantidad\":0}]}",
            "cantidad de cien|lineas[0].cantidad|{\"turnstileToken\":\"t\",\"nombre\":\"Valentina\",\"telefono\":\"3624632790\",\"formaDeEntrega\":\"RETIRO\",\"lineas\":[{\"productoId\":1,\"cantidad\":100}]}",
            "sin teléfono|telefono|{\"turnstileToken\":\"t\",\"nombre\":\"Valentina\",\"telefono\":\" \",\"formaDeEntrega\":\"RETIRO\",\"lineas\":[{\"productoId\":1,\"cantidad\":1}]}"
    })
    void unPedidoMalFormadoDa400ConElCampoSinContarParaElLimite(String caso, String campo, String cuerpo) throws Exception {
        mockMvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['" + campo + "']").exists());

        org.mockito.Mockito.verifyNoInteractions(limiteDePedidos, verificacionHumana);
    }

    @Test
    void unaNotaDeMasDe500CaracteresDa400() throws Exception {
        String cuerpo = pedido("3624632790", "RETIRO", null, cuaderno.getId(), "[]", 1)
                .replace("Tocar timbre", "x".repeat(501));

        mockMvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.nota").exists());
    }

    @Test
    void siMercadoPagoFallaAlConfirmarDa502YElPedidoQuedaComoEstaba() throws Exception {
        when(mercadoPago.crearPreferencia(any())).thenThrow(new com.catalogo.api.exception.MercadoPagoException());
        JsonNode creado = crearPedido("ENVIO", "Av. Sarmiento 1234", 2);
        long numero = creado.get("numero").asLong();
        long lineaId = lineaDe(numero);

        mockMvc.perform(post("/api/admin/pedidos/" + numero + "/confirmar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lineas\":[{\"lineaId\":" + lineaId + ",\"cantidad\":1}],\"costoDeEnvio\":1500}"))
                .andExpect(status().isBadGateway());

        java.util.Map<String, Object> fila = jdbcTemplate.queryForMap(
                "SELECT estado, total, costo_de_envio, link_de_pago, confirmado_en FROM pedido WHERE numero = ?", numero);
        assertThat(fila.get("estado")).isEqualTo("NUEVO");
        assertThat((BigDecimal) fila.get("total")).isEqualByComparingTo("11000");
        assertThat((BigDecimal) fila.get("costo_de_envio")).isEqualByComparingTo("0");
        assertThat(fila.get("link_de_pago")).isNull();
        assertThat(fila.get("confirmado_en")).isNull();
        Integer cantidad = jdbcTemplate.queryForObject(
                "SELECT cantidad FROM linea_de_pedido WHERE id = ?", Integer.class, lineaId);
        assertThat(cantidad).isEqualTo(2);
    }

    @Test
    void confirmarSinNingunaLineaDa400() throws Exception {
        JsonNode creado = crearPedido("RETIRO", null, 1);

        mockMvc.perform(post("/api/admin/pedidos/" + creado.get("numero").asLong() + "/confirmar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lineas\":[],\"costoDeEnvio\":null}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unPedidoPublicoInexistenteDa404() throws Exception {
        mockMvc.perform(get("/api/pedidos/no-existe")).andExpect(status().isNotFound());
    }

    @Test
    void losEndpointsDelPanelPidenToken() throws Exception {
        mockMvc.perform(get("/api/admin/pedidos")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/pedidos/1")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/pedidos/1/confirmar")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/pedidos/1/rechazar")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/pedidos/1/entregar")).andExpect(status().isUnauthorized());
    }

    @Test
    void elRecorridoCompletoConfirmaCobraYEntrega() throws Exception {
        JsonNode creado = crearPedido("ENVIO", "Av. Sarmiento 1234", 2);
        long numero = creado.get("numero").asLong();
        JsonNode detalle = leer(mockMvc.perform(get("/api/admin/pedidos/" + numero).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.telefono").value("5493624632790"))
                .andReturn());
        long lineaId = detalle.get("lineas").get(0).get("id").asLong();

        mockMvc.perform(post("/api/admin/pedidos/" + numero + "/confirmar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lineas\":[{\"lineaId\":" + lineaId + ",\"cantidad\":1}],\"costoDeEnvio\":1500}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CONFIRMADO"))
                .andExpect(jsonPath("$.total").value(7000))
                .andExpect(jsonPath("$.linkDePago").value("https://mp.test/pagar/pref-1"));

        mockMvc.perform(get("/api/pedidos/" + creado.get("idPublico").asString()))
                .andExpect(jsonPath("$.linkDePago").value("https://mp.test/pagar/pref-1"));

        String pagoId = String.valueOf(System.nanoTime());
        when(mercadoPago.consultarPago(pagoId)).thenReturn(Optional.of(new PagoConsultado(
                pagoId, "approved", "ARS", new BigDecimal("7000"), creado.get("idPublico").asString())));
        avisar(pagoId).andExpect(status().isOk());
        avisar(pagoId).andExpect(status().isOk());

        Integer pagos = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pago_de_mercado_pago WHERE pago_id = ?", Integer.class, pagoId);
        assertThat(pagos).isEqualTo(1);
        verify(avisos, times(1)).pedidoPagado(any());

        mockMvc.perform(post("/api/admin/pedidos/" + numero + "/entregar").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ENTREGADO"));
        mockMvc.perform(post("/api/admin/pedidos/" + numero + "/rechazar").header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict());
    }

    @Test
    void confirmarSinMercadoPagoConfiguradoDa409YElPedidoSigueNuevo() throws Exception {
        when(mercadoPago.configurado()).thenReturn(false);
        JsonNode creado = crearPedido("RETIRO", null, 1);
        long numero = creado.get("numero").asLong();
        long lineaId = lineaDe(numero);

        mockMvc.perform(post("/api/admin/pedidos/" + numero + "/confirmar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lineas\":[{\"lineaId\":" + lineaId + ",\"cantidad\":1}],\"costoDeEnvio\":null}"))
                .andExpect(status().isConflict());

        String estado = jdbcTemplate.queryForObject("SELECT estado FROM pedido WHERE numero = ?", String.class, numero);
        assertThat(estado).isEqualTo("NUEVO");
    }

    @Test
    void unAvisoConFirmaFalsaDa401YNoConsultaElPago() throws Exception {
        mockMvc.perform(post("/api/webhooks/mercadopago")
                        .param("data.id", "999")
                        .param("type", "payment")
                        .header("x-signature", "ts=1,v1=falsa")
                        .header("x-request-id", "req"))
                .andExpect(status().isUnauthorized());

        verify(mercadoPago, times(0)).consultarPago(eq("999"));
    }

    @Test
    void unTokenDeTurnstileVacioDa400SinLlamarACloudflare() throws Exception {
        mockMvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(pedidoConToken("\"\"")))
                .andExpect(status().isBadRequest());

        org.mockito.Mockito.verifyNoInteractions(verificacionHumana);
    }

    @Test
    void unPedidoSinTokenDeTurnstileDa400SinLlamarACloudflare() throws Exception {
        mockMvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(pedidoConToken("null")))
                .andExpect(status().isBadRequest());

        org.mockito.Mockito.verifyNoInteractions(verificacionHumana);
    }

    @Test
    void unTokenDeTurnstileDeMasDe2048CaracteresDa400SinLlamarACloudflare() throws Exception {
        Integer antes = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pedido", Integer.class);

        mockMvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON)
                        .content(pedidoConToken("\"" + "a".repeat(2049) + "\"")))
                .andExpect(status().isBadRequest());

        org.mockito.Mockito.verifyNoInteractions(verificacionHumana);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pedido", Integer.class)).isEqualTo(antes);
    }

    @Test
    void unTokenDeTurnstileDeExactamente2048CaracteresSeVerifica() throws Exception {
        String tokenLargo = "a".repeat(2048);

        mockMvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON)
                        .content(pedidoConToken("\"" + tokenLargo + "\"")))
                .andExpect(status().isCreated());

        verify(verificacionHumana).verificar(eq(tokenLargo), any(), eq("pedido"));
    }

    @Test
    void laVerificacionDeTurnstileCorreFueraDeTodaTransaccion() throws Exception {
        AtomicReference<Boolean> enTransaccion = new AtomicReference<>();
        doAnswer(invocacion -> {
            enTransaccion.set(TransactionSynchronizationManager.isActualTransactionActive());
            return null;
        }).when(verificacionHumana).verificar(any(), any(), any());

        crearPedido("RETIRO", null, 1);

        assertThat(enTransaccion.get()).as("¿había una transacción abierta al llamar a Turnstile?").isFalse();
    }

    @Test
    void laCreacionDeLaPreferenciaDePagoCorreFueraDeTodaTransaccion() throws Exception {
        AtomicReference<Boolean> enTransaccion = new AtomicReference<>();
        when(mercadoPago.crearPreferencia(any())).thenAnswer(invocacion -> {
            enTransaccion.set(TransactionSynchronizationManager.isActualTransactionActive());
            return new PreferenciaDePago("pref-1", "https://mp.test/pagar/pref-1");
        });
        long numero = crearPedido("RETIRO", null, 1).get("numero").asLong();

        confirmar(numero, lineaDe(numero)).andExpect(status().isOk());

        assertThat(enTransaccion.get()).as("¿había una transacción abierta al crear la preferencia?").isFalse();
    }

    @Test
    void laConsultaDelPagoDelWebhookCorreFueraDeTodaTransaccion() throws Exception {
        AtomicReference<Boolean> enTransaccion = new AtomicReference<>();
        String pagoId = String.valueOf(System.nanoTime());
        when(mercadoPago.consultarPago(pagoId)).thenAnswer(invocacion -> {
            enTransaccion.set(TransactionSynchronizationManager.isActualTransactionActive());
            return Optional.empty();
        });

        avisar(pagoId).andExpect(status().isOk());

        assertThat(enTransaccion.get()).as("¿había una transacción abierta al consultar el pago?").isFalse();
    }

    @Test
    void laMigracionV16AgregaLaColumnaVersionAlPedido() throws Exception {
        Integer columnas = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pedido' AND COLUMN_NAME = 'version'
                """, Integer.class);
        Integer migracion = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '16' AND success = 1", Integer.class);

        assertThat(columnas).isEqualTo(1);
        assertThat(migracion).isEqualTo(1);
        long numero = crearPedido("RETIRO", null, 1).get("numero").asLong();
        assertThat(jdbcTemplate.queryForObject("SELECT version FROM pedido WHERE numero = ?", Long.class, numero)).isNotNull();
    }

    @Test
    void dosActualizacionesConcurrentesDelMismoPedidoFallanLaSegundaEnVezDePisarLaPrimera() throws Exception {
        long numero = crearPedido("RETIRO", null, 1).get("numero").asLong();
        Pedido delWebhook = pedidoRepository.findById(numero).orElseThrow();
        Pedido delPanel = pedidoRepository.findById(numero).orElseThrow();

        delWebhook.setEstado(EstadoDePedido.PAGADO);
        pedidoRepository.saveAndFlush(delWebhook);
        delPanel.setEstado(EstadoDePedido.RECHAZADO);

        assertThatThrownBy(() -> pedidoRepository.saveAndFlush(delPanel))
                .isInstanceOf(OptimisticLockingFailureException.class);
        assertThat(jdbcTemplate.queryForObject("SELECT estado FROM pedido WHERE numero = ?", String.class, numero))
                .isEqualTo("PAGADO");
    }

    @Test
    void siElPedidoSeRechazaMientrasSeConfirmaLaConfirmacionDa409YNoPisaElRechazo() throws Exception {
        long numero = crearPedido("RETIRO", null, 1).get("numero").asLong();
        long lineaId = lineaDe(numero);
        AtomicInteger estadoDelRechazo = new AtomicInteger();
        when(mercadoPago.crearPreferencia(any())).thenAnswer(invocacion -> {
            estadoDelRechazo.set(CompletableFuture.supplyAsync(() -> rechazarDesdeOtraPestana(numero))
                    .get(30, TimeUnit.SECONDS));
            return new PreferenciaDePago("pref-1", "https://mp.test/pagar/pref-1");
        });

        confirmar(numero, lineaId).andExpect(status().isConflict());

        assertThat(estadoDelRechazo.get()).isEqualTo(200);
        java.util.Map<String, Object> fila = jdbcTemplate.queryForMap(
                "SELECT estado, link_de_pago FROM pedido WHERE numero = ?", numero);
        assertThat(fila.get("estado")).isEqualTo("RECHAZADO");
        assertThat(fila.get("link_de_pago")).isNull();
    }

    @Test
    void laPaginaPublicaDelPedidoNoMuestraElCodigoDelProveedorYElPanelSi() throws Exception {
        JsonNode creado = crearPedido("RETIRO", null, 1);

        String publico = mockMvc.perform(get("/api/pedidos/" + creado.get("idPublico").asString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lineas[0].nombre").exists())
                .andExpect(jsonPath("$.lineas[0].codigo").doesNotExist())
                .andExpect(jsonPath("$.lineas[0].code").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        assertThat(publico).doesNotContain(codigoDelCuaderno);

        mockMvc.perform(get("/api/admin/pedidos/" + creado.get("numero").asLong()).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lineas[0].codigo").value(codigoDelCuaderno));
    }

    @Test
    void laPaginaPublicaDelPedidoConservaElIdDeLaLineaYElDelProducto() throws Exception {
        JsonNode creado = crearPedido("RETIRO", null, 1);
        long linea = lineaDe(creado.get("numero").asLong());

        mockMvc.perform(get("/api/pedidos/" + creado.get("idPublico").asString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lineas[0].id").value(linea))
                .andExpect(jsonPath("$.lineas[0].productoId").value(cuaderno.getId()));
    }

    @Test
    void elListadoSinFiltroPonePrimeroElPedidoNuevoAunqueHaya205EntregadosMasRecientes() throws Exception {
        Long nuevo = guardarPedidos(EstadoDePedido.NUEVO, 1).getFirst();
        guardarPedidos(EstadoDePedido.ENTREGADO, 205);

        List<JsonNode> listado = listarEnElPanel("");

        assertThat(listado).hasSize(200);
        assertThat(listado.getFirst().get("numero").asLong()).isEqualTo(nuevo);
        assertThat(listado.getFirst().get("estado").asString()).isEqualTo("NUEVO");
    }

    @Test
    void elListadoDelPanelFiltradoPorEstadoTraeComoMuchoLos200MasRecientesDeEseEstado() throws Exception {
        List<Long> vencidos = guardarPedidos(EstadoDePedido.VENCIDO, 205);

        List<JsonNode> listado = listarEnElPanel("?estado=VENCIDO");

        assertThat(listado).hasSize(200);
        assertThat(listado).allSatisfy(pedido -> assertThat(pedido.get("estado").asString()).isEqualTo("VENCIDO"));
        List<Long> numeros = listado.stream().map(pedido -> pedido.get("numero").asLong()).toList();
        assertThat(numeros).containsAll(vencidos.subList(5, 205));
        assertThat(numeros).doesNotContainAnyElementsOf(vencidos.subList(0, 5));
    }

    @Test
    void elListadoDelPanelSinEstadoTraeComoMuchoLos200MasRecientes() throws Exception {
        List<Long> entregados = guardarPedidos(EstadoDePedido.ENTREGADO, 205);

        List<JsonNode> listado = listarEnElPanel("");

        assertThat(listado).hasSize(200);
        List<Long> numeros = listado.stream().map(pedido -> pedido.get("numero").asLong()).toList();
        assertThat(numeros).contains(entregados.getLast());
        assertThat(numeros).doesNotContainAnyElementsOf(entregados.subList(0, 5));
    }

    @Test
    void elFiltroPorEstadoDelListadoDelPanelTraeSoloLosDeEseEstadoContraMysql() throws Exception {
        Long nuevo = guardarPedidos(EstadoDePedido.NUEVO, 1).getFirst();
        Long rechazado = guardarPedidos(EstadoDePedido.RECHAZADO, 1).getFirst();

        List<JsonNode> rechazados = listarEnElPanel("?estado=RECHAZADO");
        List<JsonNode> nuevos = listarEnElPanel("?estado=NUEVO");
        List<JsonNode> todos = listarEnElPanel("");

        assertThat(rechazados).allSatisfy(pedido -> assertThat(pedido.get("estado").asString()).isEqualTo("RECHAZADO"));
        assertThat(rechazados).extracting(pedido -> pedido.get("numero").asLong()).contains(rechazado).doesNotContain(nuevo);
        assertThat(nuevos).allSatisfy(pedido -> assertThat(pedido.get("estado").asString()).isEqualTo("NUEVO"));
        assertThat(nuevos).extracting(pedido -> pedido.get("numero").asLong()).contains(nuevo).doesNotContain(rechazado);
        assertThat(todos).extracting(pedido -> pedido.get("numero").asLong()).contains(nuevo, rechazado);
    }

    @Test
    void elListadoSinFiltroNoDejaAfueraUnPagadoRecienteDetrasDeMuchosNuevosYEntregadosViejos() throws Exception {
        List<Long> creados = new ArrayList<>();
        try {
            creados.addAll(guardarPedidos(EstadoDePedido.NUEVO, 205));
            creados.addAll(guardarPedidos(EstadoDePedido.ENTREGADO, 5));
            Long pagado = guardarPedidos(EstadoDePedido.PAGADO, 1).getFirst();
            creados.add(pagado);

            List<JsonNode> listado = listarEnElPanel("");

            assertThat(listado).hasSize(200);
            assertThat(listado.getFirst().get("numero").asLong()).isEqualTo(pagado);
            assertThat(listado.getFirst().get("estado").asString()).isEqualTo("PAGADO");
        } finally {
            pedidoRepository.deleteAllById(creados);
        }
    }

    @Test
    void elListadoSinFiltroPoneLosNuevosYLosPagadosAntesQueElRestoAunqueElRestoSeaMasReciente() throws Exception {
        List<Long> creados = new ArrayList<>();
        try {
            Long pagado = guardarPedidos(EstadoDePedido.PAGADO, 1).getFirst();
            creados.add(pagado);
            List<Long> entregados = guardarPedidos(EstadoDePedido.ENTREGADO, 3);
            creados.addAll(entregados);
            Long nuevo = guardarPedidos(EstadoDePedido.NUEVO, 1).getFirst();
            creados.add(nuevo);

            List<JsonNode> listado = listarEnElPanel("");

            List<Long> numeros = listado.stream().map(pedido -> pedido.get("numero").asLong()).toList();
            assertThat(numeros.indexOf(nuevo)).isZero();
            assertThat(numeros).contains(pagado);
            for (Long entregado : entregados) {
                if (numeros.contains(entregado)) {
                    assertThat(numeros.indexOf(pagado)).isLessThan(numeros.indexOf(entregado));
                }
            }
            List<String> estados = listado.stream().map(pedido -> pedido.get("estado").asString()).toList();
            int primeroQueNoEspera = estados.size();
            for (int i = 0; i < estados.size(); i++) {
                if (!estados.get(i).equals("NUEVO") && !estados.get(i).equals("PAGADO")) {
                    primeroQueNoEspera = i;
                    break;
                }
            }
            assertThat(estados.subList(primeroQueNoEspera, estados.size())).doesNotContain("NUEVO", "PAGADO");
        } finally {
            pedidoRepository.deleteAllById(creados);
        }
    }

    @Test
    void unPedidoConUnaLineaNulaDa400YNoGuardaNada() throws Exception {
        Integer antes = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pedido", Integer.class);
        String cuerpo = pedido("3624632790", "RETIRO", null, cuaderno.getId(), "[]", 1)
                .replace("\"lineas\":[{", "\"lineas\":[null,{");

        mockMvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest());

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pedido", Integer.class)).isEqualTo(antes);
    }

    @Test
    void confirmarConUnaLineaNulaDa400YElPedidoSigueNuevo() throws Exception {
        long numero = crearPedido("RETIRO", null, 2).get("numero").asLong();
        long lineaId = lineaDe(numero);

        mockMvc.perform(post("/api/admin/pedidos/" + numero + "/confirmar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lineas\":[null,{\"lineaId\":" + lineaId + ",\"cantidad\":1}],\"costoDeEnvio\":null}"))
                .andExpect(status().isBadRequest());

        assertThat(jdbcTemplate.queryForObject("SELECT estado FROM pedido WHERE numero = ?", String.class, numero))
                .isEqualTo("NUEVO");
        verify(mercadoPago, times(0)).crearPreferencia(any());
    }

    @Test
    void confirmarConLaMismaLineaRepetidaDa400SinPisarLaCantidadNiCrearLaPreferencia() throws Exception {
        long numero = crearPedido("RETIRO", null, 2).get("numero").asLong();
        long lineaId = lineaDe(numero);

        mockMvc.perform(post("/api/admin/pedidos/" + numero + "/confirmar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lineas\":[{\"lineaId\":" + lineaId + ",\"cantidad\":2},{\"lineaId\":" + lineaId
                                + ",\"cantidad\":1}],\"costoDeEnvio\":null}"))
                .andExpect(status().isBadRequest());

        assertThat(jdbcTemplate.queryForObject("SELECT estado FROM pedido WHERE numero = ?", String.class, numero))
                .isEqualTo("NUEVO");
        assertThat(jdbcTemplate.queryForObject("SELECT cantidad FROM linea_de_pedido WHERE id = ?", Integer.class, lineaId))
                .isEqualTo(2);
        verify(mercadoPago, times(0)).crearPreferencia(any());
    }

    @Test
    void rechazarUnPedidoConfirmadoVenceLaPreferenciaFueraDeTodaTransaccion() throws Exception {
        AtomicReference<Boolean> enTransaccion = new AtomicReference<>();
        doAnswer(invocacion -> {
            enTransaccion.set(TransactionSynchronizationManager.isActualTransactionActive());
            return null;
        }).when(mercadoPago).vencerPreferencia(any());
        long numero = crearPedido("RETIRO", null, 1).get("numero").asLong();
        confirmar(numero, lineaDe(numero)).andExpect(status().isOk());

        mockMvc.perform(post("/api/admin/pedidos/" + numero + "/rechazar").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RECHAZADO"));

        verify(mercadoPago).vencerPreferencia("pref-1");
        assertThat(enTransaccion.get()).as("¿había una transacción abierta al vencer la preferencia?").isFalse();
    }

    @Test
    void siMercadoPagoFallaAlVencerLaPreferenciaElRechazoQuedaGuardadoConSuEnlace() throws Exception {
        org.mockito.Mockito.doThrow(new com.catalogo.api.exception.MercadoPagoException())
                .when(mercadoPago).vencerPreferencia(any());
        long numero = crearPedido("RETIRO", null, 1).get("numero").asLong();
        confirmar(numero, lineaDe(numero)).andExpect(status().isOk());

        mockMvc.perform(post("/api/admin/pedidos/" + numero + "/rechazar").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RECHAZADO"));

        java.util.Map<String, Object> fila = jdbcTemplate.queryForMap(
                "SELECT estado, link_de_pago, preferencia_id FROM pedido WHERE numero = ?", numero);
        assertThat(fila.get("estado")).isEqualTo("RECHAZADO");
        assertThat(fila.get("link_de_pago")).isEqualTo("https://mp.test/pagar/pref-1");
        assertThat(fila.get("preferencia_id")).isEqualTo("pref-1");
    }

    private List<Long> guardarPedidos(EstadoDePedido estado, int cuantos) {
        Instant desde = Instant.now();
        List<Pedido> pedidos = new ArrayList<>();
        for (int i = 0; i < cuantos; i++) {
            pedidos.add(Pedido.builder()
                    .idPublico(UUID.randomUUID().toString())
                    .nombreDelCliente("Cliente " + i)
                    .telefono("5493624632790")
                    .formaDeEntrega(FormaDeEntrega.RETIRO)
                    .estado(estado)
                    .costoDeEnvio(BigDecimal.ZERO)
                    .total(new BigDecimal("1000.00"))
                    .creadoEn(desde.plusMillis(i))
                    .build());
        }
        return pedidoRepository.saveAll(pedidos).stream().map(Pedido::getNumero).sorted().toList();
    }

    private List<JsonNode> listarEnElPanel(String consulta) throws Exception {
        JsonNode cuerpo = leer(mockMvc.perform(get("/api/admin/pedidos" + consulta).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn());
        List<JsonNode> pedidos = new ArrayList<>();
        cuerpo.forEach(pedidos::add);
        return pedidos;
    }

    private org.springframework.test.web.servlet.ResultActions confirmar(long numero, long lineaId) throws Exception {
        return mockMvc.perform(post("/api/admin/pedidos/" + numero + "/confirmar")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"lineas\":[{\"lineaId\":" + lineaId + ",\"cantidad\":1}],\"costoDeEnvio\":null}"));
    }

    private int rechazarDesdeOtraPestana(long numero) {
        try {
            return mockMvc.perform(post("/api/admin/pedidos/" + numero + "/rechazar").header("Authorization", "Bearer " + token))
                    .andReturn().getResponse().getStatus();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String pedidoConToken(String tokenEnJson) {
        String cuerpo = pedido("3624632790", "RETIRO", null, cuaderno.getId(), "[]", 1);
        return cuerpo.replace("\"turnstileToken\":\"t\"", "\"turnstileToken\":" + tokenEnJson);
    }

    private org.springframework.test.web.servlet.ResultActions avisar(String pagoId) throws Exception {
        String ts = String.valueOf(System.currentTimeMillis());
        String requestId = "req-" + pagoId;
        return mockMvc.perform(post("/api/webhooks/mercadopago")
                .param("data.id", pagoId)
                .param("type", "payment")
                .header("x-signature", "ts=" + ts + ",v1=" + hmac("id:" + pagoId + ";request-id:" + requestId + ";ts:" + ts + ";"))
                .header("x-request-id", requestId));
    }

    private long lineaDe(long numero) {
        Long id = jdbcTemplate.queryForObject("SELECT id FROM linea_de_pedido WHERE pedido_numero = ?", Long.class, numero);
        return id == null ? 0 : id;
    }

    private JsonNode crearPedido(String entrega, String direccion, int cantidad) throws Exception {
        return leer(mockMvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(pedido(
                        "0362 15 4632790", entrega, direccion, cuaderno.getId(), "[" + tapaDura.getId() + "]", cantidad)))
                .andExpect(status().isCreated())
                .andReturn());
    }

    private static String pedido(String telefono, String entrega, String direccion, Long productoId, String variantes, int cantidad) {
        boolean envio = "ENVIO".equals(entrega);
        return pedidoEn(telefono, entrega, direccion, envio ? "-27.4513" : "null", envio ? "-58.9867" : "null",
                productoId, variantes, cantidad);
    }

    private static String pedidoEn(String telefono, String entrega, String direccion, String latitud, String longitud,
                                   Long productoId, String variantes, int cantidad) {
        String direccionJson = direccion == null ? "null" : "\"" + direccion + "\"";
        return """
                {"turnstileToken":"t","nombre":"Valentina","telefono":"%s","formaDeEntrega":"%s","direccion":%s,
                 "latitud":%s,"longitud":%s,
                 "nota":"Tocar timbre","lineas":[{"productoId":%d,"varianteIds":%s,"precio":1,"cantidad":%d}]}
                """.formatted(telefono, entrega, direccionJson, latitud, longitud, productoId, variantes, cantidad);
    }

    private JsonNode crearPedidoEn(String entrega, String direccion, String latitud, String longitud) throws Exception {
        return leer(mockMvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(pedidoEn(
                        "0362 15 4632790", entrega, direccion, latitud, longitud, cuaderno.getId(),
                        "[" + tapaDura.getId() + "]", 1)))
                .andExpect(status().isCreated())
                .andReturn());
    }

    private JsonNode leer(MvcResult resultado) throws Exception {
        return objectMapper.readTree(resultado.getResponse().getContentAsString());
    }

    private static String hmac(String texto) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRETO.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(texto.getBytes(StandardCharsets.UTF_8)));
    }

    private String obtenerToken() throws Exception {
        MvcResult login = mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"admin","password":"test-password-123","turnstileToken":"turnstile-token"}"""))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(login.getResponse().getContentAsString()).get("token").asString();
    }
}
