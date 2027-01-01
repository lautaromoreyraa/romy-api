package com.catalogo.api.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.exception.PlanillaDePreciosException;
import com.catalogo.api.fixture.FixtureDeMysql;
import com.catalogo.api.fixture.ListaDelProveedorDePrueba;
import com.catalogo.api.service.foto.SubidaACloudinaryService;
import com.catalogo.api.service.precio.DescargaDePlanillaService;
import com.catalogo.api.service.precio.SincronizacionDePreciosService;
import com.catalogo.api.service.verificacionHumana.VerificacionHumanaService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Import(FixtureDeMysql.class)
@SpringBootTest(properties = {
        "app.precios.url=https://principal.test/lista",
        "app.precios.vigencia=0s",
        "app.jwt.secret=integration-test-secret-key-at-least-32-bytes-long",
        "app.jwt.expiration-hours=8",
        "app.admin.username=admin",
        "app.admin.password-hash=$2a$10$1lBUFJewmbH3jPlhO7yFEuCRUTSGxf26k7CByJ4HqBvVA2GVdb/xu"
})
@AutoConfigureMockMvc
class VariosProveedoresIntegrationTest {

    private static final String PROVEEDORES = "/api/admin/proveedores";
    private static final String PRODUCTOS = "/api/admin/products";
    private static final String LISTA = "/api/admin/lista-del-proveedor";
    private static final String SINCRONIZAR = "/api/admin/precios/sincronizar";
    private static final String PRINCIPAL = "https://principal.test/lista";
    private static final String CSV = "https://otro.test/lista";
    private static final String FOTOS = "https://otro.test/fotos/";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate sql;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SincronizacionDePreciosService precios;

    @MockitoBean
    private VerificacionHumanaService verificacionHumana;

    @MockitoBean
    private DescargaDePlanillaService descarga;

    @MockitoBean
    private SubidaACloudinaryService subida;

    private String token;
    private long categoria;

    @BeforeEach
    void preparar() throws Exception {
        token = obtenerToken();
        sql.update("DELETE FROM product");
        sql.update("DELETE FROM category");
        sql.update("DELETE FROM articulo_de_proveedor");
        sql.update("DELETE FROM importacion_de_lista");
        sql.update("INSERT INTO category (name) VALUES ('Papeles')");
        categoria = sql.queryForObject("SELECT MAX(id) FROM category", Long.class);
        sql.update("DELETE FROM business_config");
        sql.update("INSERT INTO business_config (name,whatsapp_number,currency,margen_porcentaje) VALUES ('Romy','123','ARS',40)");
        if (sql.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='proveedor'", Integer.class) > 0) {
            sql.update("DELETE FROM proveedor WHERE id<>1");
            sql.update("UPDATE proveedor SET url_de_planilla=?, url_de_fotos='https://principal.test/fotos/' WHERE id=1", PRINCIPAL);
        }
    }

    @Test
    void exigeTokenParaAdministrarProveedoresYListas() throws Exception {
        for (var solicitud : List.of(get(PROVEEDORES), post(PROVEEDORES), put(PROVEEDORES + "/1"),
                get(LISTA), get(LISTA + "/importaciones/ultima"), multipart(LISTA), post(LISTA + "/cargar"),
                post(SINCRONIZAR))) {
            mockMvc.perform(solicitud).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void noPermiteDarDeBajaUnProveedor() throws Exception {
        long id = crear("Sur", null, null);
        panel(delete(PROVEEDORES + "/" + id)).andExpect(status().is4xxClientError());
        panel(get(PROVEEDORES)).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", org.hamcrest.Matchers.hasItem(Math.toIntExact(id))));
    }

    @Test
    void creaEditaYListaPorNombreConLasDosUrlsOpcionales() throws Exception {
        long id = crear("Zeta", null, null);
        enviar(put(PROVEEDORES + "/" + id), new Datos("Alfa", CSV, FOTOS)).andExpect(status().isOk());
        panel(get(PROVEEDORES)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].nombre").value("Alfa"))
                .andExpect(jsonPath("$[0].urlDePlanilla").value(CSV))
                .andExpect(jsonPath("$[0].urlDeFotos").value(FOTOS))
                .andExpect(jsonPath("$[1].nombre").value("Proveedor principal"));
    }

    @Test
    void rechazaNombresRepetidosAlCrearYEditarYDevuelve404SiNoExiste() throws Exception {
        long id = crear("Otro", null, null);
        var repetido = new Datos("PROVEEDOR PRINCIPAL", null, null);
        enviar(post(PROVEEDORES), repetido).andExpect(status().isConflict());
        enviar(put(PROVEEDORES + "/" + id), repetido).andExpect(status().isConflict());
        enviar(put(PROVEEDORES + "/99999"), new Datos("Nuevo", null, null)).andExpect(status().isNotFound());
    }

    @Test
    void admiteLosMaximosYValidaAmbasUrlsYElNombreEnAltaYEdicion() throws Exception {
        String url = "https://ejemplo.test/" + "a".repeat(479);
        long id = crear("N".repeat(120), url, url);
        for (Datos datos : List.of(new Datos(" ", null, null), new Datos(null, null, null),
                new Datos("X".repeat(121), null, null), new Datos("Otro", url + "a", null),
                new Datos("Otro", null, url + "a"), new Datos("Otro", "http://otro.test", null),
                new Datos("Otro", null, "http://otro.test"))) {
            enviar(post(PROVEEDORES), datos).andExpect(status().isBadRequest());
            enviar(put(PROVEEDORES + "/" + id), datos).andExpect(status().isBadRequest());
        }
    }

    @Test
    void soloElPanelExponeElProveedorAsignadoAlCrearYEditar() throws Exception {
        long otro = crear("Distribuidora", null, null);
        long id = producto(otro, "ABC");
        panel(get(PRODUCTOS)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].proveedorId").value(otro))
                .andExpect(jsonPath("$[0].proveedorNombre").value("Distribuidora"));
        for (String ruta : List.of("/api/products", "/api/products/" + id)) {
            String json = mockMvc.perform(get(ruta)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertThat(json).contains("Cuaderno").doesNotContainIgnoringCase("proveedor").doesNotContain("Distribuidora");
        }
        enviar(put(PRODUCTOS + "/" + id), cuerpo(1, "ABC")).andExpect(status().isOk())
                .andExpect(jsonPath("$.proveedorId").value(1))
                .andExpect(jsonPath("$.proveedorNombre").value("Proveedor principal"));
        enviar(put(PRODUCTOS + "/" + id), cuerpo(99999, "XYZ")).andExpect(status().isNotFound());
        enviar(post(PRODUCTOS), cuerpo(99999, "XYZ")).andExpect(status().isNotFound());
    }

    @Test
    void unProductoSinCodigoRecibeElProveedorInicial() throws Exception {
        var manual = Map.of("categoryId", categoria, "name", "Manual", "price", 50, "active", true);
        var respuesta = enviar(post(PRODUCTOS), manual).andExpect(status().isCreated());
        JsonNode producto = leer(respuesta);
        assertThat(producto.path("proveedorId").asLong()).isOne();
        assertThat(producto.path("proveedorNombre").asString()).isEqualTo("Proveedor principal");
        enviar(put(PRODUCTOS + "/" + producto.get("id").asLong()), manual).andExpect(status().isOk());
    }

    @Test
    void rechazaElExcelDeUnProveedorInexistente() throws Exception {
        enviarExcel(99999, "123").andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ABC", "33754"})
    void reemplazarElExcelDeAConservaLosArticulosPreciosYUltimaImportacionDeB(String codigo) throws Exception {
        long otro = crear("Otro", null, null);
        long a = producto(1, codigo);
        long b = producto(otro, codigo);
        subir(1, "111");
        long importacion = subir(otro, codigo);
        sql.update("UPDATE product SET price=35 WHERE id=?", b);

        subir(1, codigo);

        precio(a, "280");
        precio(b, "35");
        assertThat(ultima(otro).get("id").asLong()).isEqualTo(importacion);
        assertThat(sql.queryForList("SELECT proveedor_id FROM articulo_de_proveedor WHERE codigo=?", Long.class, codigo))
                .containsExactlyInAnyOrder(1L, otro);
        assertThat(sql.queryForObject("SELECT COUNT(*) FROM articulo_de_proveedor", Integer.class)).isEqualTo(2);
    }

    @Test
    void recalculaConUnMargenComunYElCostoPropioDeCadaProveedor() throws Exception {
        long otro = crear("Otro", null, null);
        long a = producto(1, "123");
        long b = producto(otro, "123");
        subir(1, "123");
        subir(otro, "123");
        enviar(put(PROVEEDORES + "/" + otro), new Datos("Otro", CSV, null)).andExpect(status().isOk());
        when(descarga.descargar(CSV)).thenReturn("codigo,precio\n123,400\n");
        panel(post(SINCRONIZAR).param("proveedorId", String.valueOf(otro))).andExpect(status().isOk());
        precio(b, "560");
        enviar(put("/api/admin/business-config/margen"), Map.of("margenPorcentaje", 50)).andExpect(status().isOk());
        precio(a, "300");
        precio(b, "600");
    }

    @Test
    void buscarYCargarDistinguenElMismoCodigoYSinUrlNoEncolaFotos() throws Exception {
        long otro = crear("Otro", null, null);
        producto(1, "123");
        subir(1, "123");
        subir(otro, "123");
        when(subida.configurada()).thenReturn(true);

        buscar(1, true);
        buscar(otro, false);
        cargar(otro).andExpect(jsonPath("$.fotosEnCola").value(0));
        buscar(otro, true);
        assertThat(sql.queryForList("SELECT proveedor_id FROM product WHERE code='123'", Long.class))
                .containsExactlyInAnyOrder(1L, otro);
        org.mockito.Mockito.verify(subida, org.mockito.Mockito.never()).subirDesdeUrl(anyString(), anyString());
    }

    @Test
    void traeLaFotoDesdeElProveedorDelProducto() throws Exception {
        long otro = crear("Otro", null, FOTOS);
        producto(1, "123");
        subir(otro, "123");
        when(subida.configurada()).thenReturn(true);
        when(subida.subirDesdeUrl(anyString(), anyString())).thenReturn("https://foto.test/123.jpg");
        cargar(otro).andExpect(jsonPath("$.fotosEnCola").value(1));
        long id = sql.queryForObject("SELECT id FROM product WHERE proveedor_id=?", Long.class, otro);
        verify(subida, timeout(5000)).subirDesdeUrl(FOTOS + "123.jpg", "producto-" + id);
        long limite = System.nanoTime() + java.time.Duration.ofSeconds(5).toNanos();
        while (sql.queryForObject("SELECT image_url FROM product WHERE id=?", String.class, id) == null) {
            assertThat(System.nanoTime()).isLessThan(limite);
            Thread.sleep(50);
        }
        assertThat(sql.queryForObject("SELECT image_url FROM product WHERE id=?", String.class, id))
                .isEqualTo("https://foto.test/123.jpg");
        assertThat(sql.queryForObject("SELECT image_url FROM product WHERE proveedor_id=1", String.class)).isNull();
    }

    @Test
    void sincronizarSoloAActualizaAbcDeAYConservaAbcDeB() throws Exception {
        long otro = crear("Otro", CSV, null);
        long a = producto(otro, "ABC");
        long b = producto(1, "ABC");
        when(descarga.descargar(CSV)).thenReturn("codigo,precio\nABC,350\nZZ,500\n");
        panel(post(SINCRONIZAR).param("proveedorId", String.valueOf(otro))).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].proveedorId").value(otro))
                .andExpect(jsonPath("$[0].nombre").value("Otro"))
                .andExpect(jsonPath("$[0].actualizados").value(1))
                .andExpect(jsonPath("$[0].sinCambios").value(0))
                .andExpect(jsonPath("$[0].codigosSinProducto[0]").value("ZZ"))
                .andExpect(jsonPath("$[0].filasInvalidas").isEmpty());
        precio(a, "490");
        precio(b, "50");
        verify(descarga, org.mockito.Mockito.never()).descargar(PRINCIPAL);
    }

    @Test
    void sinFiltroSincronizaTodasLasPlanillasConfiguradas() throws Exception {
        long otro = crear("Otro", CSV, null);
        long sin = crear("Sin lista", null, null);
        long a = producto(1, "ABC");
        long b = producto(otro, "ABC");
        when(descarga.descargar(PRINCIPAL)).thenReturn("codigo,precio\nABC,350\n");
        when(descarga.descargar(CSV)).thenReturn("codigo,precio\nABC,400\n");
        panel(post(SINCRONIZAR).param("proveedorId", String.valueOf(sin))).andExpect(status().isBadRequest());
        panel(post(SINCRONIZAR)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[*].nombre", org.hamcrest.Matchers.containsInAnyOrder("Proveedor principal", "Otro")));
        precio(a, "490");
        precio(b, "560");
    }

    @Test
    void laPlanillaExplicitaDelPrincipalTienePrioridadSobreLaVariable() throws Exception {
        enviar(put(PROVEEDORES + "/1"), new Datos("Proveedor principal", CSV, null)).andExpect(status().isOk());
        when(descarga.descargar(CSV)).thenReturn("codigo,precio\nABC,350\n");
        panel(post(SINCRONIZAR).param("proveedorId", "1")).andExpect(status().isOk());
        verify(descarga).descargar(CSV);
        verify(descarga, org.mockito.Mockito.never()).descargar(PRINCIPAL);
    }

    @Test
    void alVencerContinuaConLaSegundaPlanillaSiFallaLaPrimera() throws Exception {
        long otro = crear("Zeta", CSV, null);
        long id = producto(otro, "ABC");
        when(descarga.descargar(PRINCIPAL)).thenThrow(PlanillaDePreciosException.class);
        when(descarga.descargar(CSV)).thenReturn("codigo,precio\nABC,380\n");
        precios.sincronizarSiVencio();
        verify(descarga, timeout(5000)).descargar(PRINCIPAL);
        verify(descarga, timeout(5000)).descargar(CSV);
        org.awaitility.Awaitility.await().untilAsserted(() -> precio(id, "532"));
    }

    private void buscar(long proveedor, boolean cargado) throws Exception {
        panel(get(LISTA).param("proveedorId", String.valueOf(proveedor)).param("buscar", "123")
                .param("pagina", "0").param("tamanio", "10")).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.articulos[0].codigo").value("123"))
                .andExpect(jsonPath("$.articulos[0].yaCargado").value(cargado));
    }

    private ResultActions cargar(long proveedor) throws Exception {
        return enviar(post(LISTA + "/cargar"), Map.of("proveedorId", proveedor, "categoryId", categoria,
                "codigos", List.of("123"))).andExpect(status().isOk()).andExpect(jsonPath("$.creados").value(1));
    }

    private ResultActions enviarExcel(long proveedor, String codigo) throws Exception {
        byte[] excel = ListaDelProveedorDePrueba.delProveedor().articulo(codigo, "PAPEL", "1", "$ 200,00").bytes();
        return mockMvc.perform(multipart(LISTA).file(new MockMultipartFile("archivo", "lista.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", excel))
                .header("Authorization", "Bearer " + token)
                .param("proveedorId", String.valueOf(proveedor)));
    }

    private long subir(long proveedor, String codigo) throws Exception {
        long id = leer(enviarExcel(proveedor, codigo).andExpect(status().isAccepted())).get("id").asLong();
        long limite = System.nanoTime() + java.time.Duration.ofSeconds(20).toNanos();
        JsonNode resultado = ultima(proveedor);
        while ("EN_PROCESO".equals(resultado.path("estado").asString())) {
            assertThat(System.nanoTime()).isLessThan(limite);
            Thread.sleep(50);
            resultado = ultima(proveedor);
        }
        assertThat(resultado.path("id").asLong()).isEqualTo(id);
        assertThat(resultado.path("estado").asString()).isEqualTo("TERMINADA");
        return id;
    }

    private JsonNode ultima(long proveedor) throws Exception {
        return leer(panel(get(LISTA + "/importaciones/ultima").param("proveedorId", String.valueOf(proveedor)))
                .andExpect(status().isOk()));
    }

    private void precio(long id, String esperado) {
        assertThat(sql.queryForObject("SELECT price FROM product WHERE id=?", java.math.BigDecimal.class, id))
                .isEqualByComparingTo(esperado);
    }

    private record Datos(String nombre, String urlDePlanilla, String urlDeFotos) {
    }

    private long crear(String nombre, String planilla, String fotos) throws Exception {
        return leer(enviar(post(PROVEEDORES), new Datos(nombre, planilla, fotos))
                .andExpect(status().isCreated())).get("id").asLong();
    }

    private Map<String, Object> cuerpo(long proveedor, String codigo) {
        return Map.of("categoryId", categoria, "name", "Cuaderno", "price", 50, "active", true,
                "code", codigo, "proveedorId", proveedor);
    }

    private long producto(long proveedor, String codigo) throws Exception {
        return leer(enviar(post(PRODUCTOS), cuerpo(proveedor, codigo)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.proveedorId").value(proveedor))).get("id").asLong();
    }

    private ResultActions enviar(MockHttpServletRequestBuilder solicitud, Object cuerpo) throws Exception {
        return panel(solicitud.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(cuerpo)));
    }

    private ResultActions panel(MockHttpServletRequestBuilder solicitud) throws Exception {
        return mockMvc.perform(solicitud.header("Authorization", "Bearer " + token));
    }

    private JsonNode leer(ResultActions respuesta) throws Exception {
        return objectMapper.readTree(respuesta.andReturn().getResponse().getContentAsByteArray());
    }

    private String obtenerToken() throws Exception {
        var login = mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"admin","password":"test-password-123","turnstileToken":"turnstile-token"}"""))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(login.getResponse().getContentAsString()).get("token").asString();
    }

    private static String planillaAlArrancar;

    @org.junit.jupiter.api.BeforeAll
    static void leerLaConfiguracionInicial(@Autowired JdbcTemplate base) {
        planillaAlArrancar = base.queryForObject("SELECT url_de_planilla FROM proveedor WHERE id=1", String.class);
    }

    @Test
    void alArrancarCopiaLaUrlAlProveedorInicial() {
        assertThat(planillaAlArrancar).isEqualTo(PRINCIPAL);
    }

    @Test
    void quitarLaPlanillaDelPrincipalDesactivaLaSincronizacionIndividual() throws Exception {
        enviar(put(PROVEEDORES + "/1"), new Datos("Proveedor principal", null, null)).andExpect(status().isOk());
        panel(post(SINCRONIZAR).param("proveedorId", "1")).andExpect(status().isBadRequest());
        org.mockito.Mockito.verifyNoInteractions(descarga);
    }

    @Test
    void cargarEncuentraElCodigoAunqueCambienLasMayusculas() throws Exception {
        subir(1, "ABC");
        enviar(post(LISTA + "/cargar"), Map.of("proveedorId", 1, "categoryId", categoria,
                "codigos", List.of("abc"))).andExpect(status().isOk()).andExpect(jsonPath("$.creados").value(1));
        assertThat(sql.queryForObject("SELECT price FROM product WHERE code='ABC'", Integer.class)).isEqualTo(280);
    }

    private ResultActions margen(String valor) throws Exception {
        return enviar(put("/api/admin/business-config/margen"), Map.of("margenPorcentaje", new java.math.BigDecimal(valor)));
    }

    @Test
    void elMargenAdmiteDosDecimalesYRechazaElTercero() throws Exception {
        margen("12.34").andExpect(status().isOk());
        margen("12.345").andExpect(status().isBadRequest());
        panel(get("/api/admin/business-config")).andExpect(jsonPath("$.margenPorcentaje").value(12.34));
    }

    @Test
    void rechazaElMargenQueDesbordaConElNombreDelProductoYSinCambiosParciales() throws Exception {
        margen("0").andExpect(status().isOk());
        long normal = producto(1, "AAA");
        long caro = producto(1, "BBB");
        sql.update("UPDATE product SET name='Resma especial' WHERE id=?", caro);
        when(descarga.descargar(PRINCIPAL)).thenReturn("codigo,precio\nAAA,100\nBBB,80000000\n");
        panel(post(SINCRONIZAR)).andExpect(status().isOk());
        precio(caro, "80000000");
        margen("40").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", org.hamcrest.Matchers.containsString("Resma especial")));
        precio(normal, "100");
        precio(caro, "80000000");
        panel(get("/api/admin/business-config")).andExpect(jsonPath("$.margenPorcentaje").value(0.0));
    }

    private JsonNode unicoProducto() throws Exception {
        return leer(panel(get(PRODUCTOS)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))).get(0);
    }

    private ResultActions editar(long id, long version, int precio) throws Exception {
        var datos = new java.util.HashMap<>(cuerpo(1, "ABC"));
        datos.put("price", precio);
        datos.put("version", version);
        return enviar(put(PRODUCTOS + "/" + id), datos);
    }

    @Test
    void elCsvGuardaElCostoAplicaElMargenYLaEdicionViejaNoRevierteElCambio() throws Exception {
        long id = producto(1, "ABC");
        var antes = unicoProducto();
        assertThat(antes.has("costo")).isTrue();
        assertThat(antes.path("costo").isNull()).isTrue();
        assertThat(antes.path("version").isIntegralNumber()).isTrue();
        long version = antes.get("version").asLong();
        when(descarga.descargar(PRINCIPAL)).thenReturn("codigo,precio\nABC,350\n");
        panel(post(SINCRONIZAR)).andExpect(status().isOk());
        var despues = unicoProducto();
        assertThat(despues.get("version").asLong()).isGreaterThan(version);
        assertThat(despues.get("costo").asDouble()).isEqualTo(350);
        assertThat(despues.get("precioEditadoAMano").booleanValue()).isFalse();
        editar(id, version, 51).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("El producto cambió mientras lo editabas"));
        precio(id, "490");
    }

    @Test
    void elPrecioManualSobreviveAlCsvAlExcelYAlMargenHastaVolverAlCalculado() throws Exception {
        long id = producto(1, "ABC");
        when(descarga.descargar(PRINCIPAL)).thenReturn("codigo,precio\nABC,350\n", "codigo,precio\nABC,400\n");
        panel(post(SINCRONIZAR)).andExpect(status().isOk());
        editar(id, unicoProducto().path("version").asLong(), 777).andExpect(status().isOk())
                .andExpect(jsonPath("$.precioEditadoAMano").value(true));
        panel(post(SINCRONIZAR)).andExpect(status().isOk());
        precio(id, "777");
        assertThat(unicoProducto().get("costo").asDouble()).isEqualTo(400);
        subir(1, "ABC");
        precio(id, "777");
        assertThat(unicoProducto().get("costo").asDouble()).isEqualTo(200);
        margen("50").andExpect(status().isOk());
        precio(id, "777");
        assertThat(unicoProducto().get("precioEditadoAMano").booleanValue()).isTrue();
        panel(post(PRODUCTOS + "/" + id + "/precio-calculado")).andExpect(status().is2xxSuccessful());
        precio(id, "300");
        assertThat(unicoProducto().get("precioEditadoAMano").booleanValue()).isFalse();
        margen("60").andExpect(status().isOk());
        precio(id, "320");
    }

    @Test
    void noPuedeVolverAlPrecioCalculadoSinCosto() throws Exception {
        long id = producto(1, "ABC");
        panel(post(PRODUCTOS + "/" + id + "/precio-calculado")).andExpect(status().isBadRequest());
        precio(id, "50");
    }

    @Test
    void editarSinCambiarElPrecioNoLoMarcaComoManual() throws Exception {
        long id = producto(1, "ABC");
        when(descarga.descargar(PRINCIPAL)).thenReturn("codigo,precio\nABC,350\n");
        panel(post(SINCRONIZAR)).andExpect(status().isOk());
        var datos = new java.util.HashMap<>(cuerpo(1, "ABC"));
        datos.put("name", "Cuaderno rayado");
        datos.put("price", 490);
        datos.put("version", unicoProducto().path("version").asLong());
        enviar(put(PRODUCTOS + "/" + id), datos).andExpect(status().isOk());
        margen("50").andExpect(status().isOk());
        precio(id, "525");
        assertThat(unicoProducto().path("precioEditadoAMano").isBoolean()).isTrue();
        assertThat(unicoProducto().get("precioEditadoAMano").booleanValue()).isFalse();
    }

    @Test
    void soloUnCambioDePrecioPorCsvAvanzaLaFechaPublica() throws Exception {
        producto(1, "ABC");
        when(descarga.descargar(PRINCIPAL)).thenReturn("codigo,precio\nABC,350\n");
        panel(post(SINCRONIZAR)).andExpect(status().isOk());
        mockMvc.perform(get("/api/config")).andExpect(jsonPath("$.preciosActualizadosEn").isNotEmpty());
        sql.update("UPDATE business_config SET precios_actualizados_en='2020-01-01 00:00:00'");
        panel(post(SINCRONIZAR)).andExpect(status().isOk());
        mockMvc.perform(get("/api/config")).andExpect(jsonPath("$.preciosActualizadosEn").value("2020-01-01T00:00:00Z"));
    }

    @Test
    void guardarSoloHorariosConservaElLogoYLosDemasDatosYElLogoVacioLoQuita() throws Exception {
        String ruta = "/api/admin/business-config";
        String logo = "https://res.cloudinary.com/demo/logo.png";
        sql.update("UPDATE business_config SET logo_url=?, whatsapp_number='5493624123456',direccion='Calle 1'", logo);
        enviar(put(ruta), Map.of("horarios", "Lunes")).andExpect(status().isOk());
        panel(get(ruta)).andExpect(jsonPath("$.horarios").value("Lunes"))
                .andExpect(jsonPath("$.logoUrl").value(logo)).andExpect(jsonPath("$.name").value("Romy"))
                .andExpect(jsonPath("$.whatsappNumber").value("5493624123456"))
                .andExpect(jsonPath("$.direccion").value("Calle 1"));
        enviar(put(ruta), Map.of("logoUrl", "")).andExpect(status().isOk());
        panel(get(ruta)).andExpect(jsonPath("$.logoUrl").isEmpty()).andExpect(jsonPath("$.horarios").value("Lunes"));
    }

    @Test
    void omitirSoloElLogoNoLoBorra() throws Exception {
        String logo = "https://res.cloudinary.com/demo/logo.png";
        sql.update("UPDATE business_config SET logo_url=?", logo);
        enviar(put("/api/admin/business-config"), Map.of("name", "Otro", "whatsappNumber", "5493624123456"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.logoUrl").value(logo));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void rechazaElNombreOWhatsappVaciosSiEstanPresentes(String vacio) throws Exception {
        String ruta = "/api/admin/business-config";
        enviar(put(ruta), Map.of("name", vacio, "whatsappNumber", "5493624123456")).andExpect(status().isBadRequest());
        enviar(put(ruta), Map.of("name", "Romy", "whatsappNumber", vacio)).andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void elCatalogoRespondeConElPrecioDeLaBaseMientrasSeDescargaLaPlanilla(boolean detalle) throws Exception {
        long id = producto(1, "ABC");
        var inicio = new java.util.concurrent.CountDownLatch(1);
        var liberar = new java.util.concurrent.CountDownLatch(1);
        when(descarga.descargar(PRINCIPAL)).thenAnswer(llamada -> {
            inicio.countDown();
            liberar.await(10, java.util.concurrent.TimeUnit.SECONDS);
            return "codigo,precio\nABC,350\n";
        });
        try (var tareas = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            var respuesta = tareas.submit(() -> mockMvc.perform(get(detalle ? "/api/products/" + id : "/api/products")));
            try {
                assertThat(inicio.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
                respuesta.get(2, java.util.concurrent.TimeUnit.SECONDS).andExpect(status().isOk())
                        .andExpect(jsonPath(detalle ? "$.price" : "$[0].price").value(50.0));
            } finally {
                liberar.countDown();
            }
        }
        org.awaitility.Awaitility.await().untilAsserted(() -> precio(id, "490"));
    }

    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    private com.catalogo.api.repository.ProductRepository productos;

    @Test
    void laEscrituraDelCsvNoRevierteUnaReasignacionNiElStockNiLaFotoDelPanel() throws Exception {
        long id = producto(1, "ABC");
        long otro = crear("Otro", null, null);
        var cambio = new java.util.concurrent.atomic.AtomicBoolean();
        org.mockito.Mockito.doAnswer(llamada -> {
            var leidos = org.mockito.Mockito.mockingDetails(productos).getMockCreationSettings()
                    .getDefaultAnswer().answer(llamada);
            if (cambio.compareAndSet(false, true)) {
                try (var tareas = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
                    tareas.submit(() -> {
                        var datos = new java.util.HashMap<>(cuerpo(otro, "ABC"));
                        datos.put("sinStock", true);
                        datos.put("imageUrl", "https://res.cloudinary.com/demo/foto.jpg");
                        datos.put("version", unicoProducto().path("version").asLong());
                        enviar(put(PRODUCTOS + "/" + id), datos).andExpect(status().isOk());
                        return true;
                    }).get(5, java.util.concurrent.TimeUnit.SECONDS);
                }
            }
            return leidos;
        }).when(productos).findByProveedorIdAndCodeIsNotNull(1L);
        when(descarga.descargar(PRINCIPAL)).thenReturn("codigo,precio\nABC,350\n");
        panel(post(SINCRONIZAR)).andExpect(resultado -> assertThat(resultado.getResponse().getStatus()).isIn(200, 409, 502));
        assertThat(cambio.get()).isTrue();
        panel(get(PRODUCTOS)).andExpect(jsonPath("$[0].proveedorId").value(otro))
                .andExpect(jsonPath("$[0].sinStock").value(true))
                .andExpect(jsonPath("$[0].imageUrl").value("https://res.cloudinary.com/demo/foto.jpg"));
        precio(id, "50");
    }

    @Test
    void guardarDosVecesSeguidasConLaVersionDevueltaPorLaEdicionNoDa409() throws Exception {
        long id = producto(1, "ABC");
        long versionInicial = unicoProducto().get("version").asLong();

        JsonNode primera = leer(editar(id, versionInicial, 60).andExpect(status().isOk()));
        assertThat(primera.get("version").asLong()).isGreaterThan(versionInicial);

        JsonNode segunda = leer(editar(id, primera.get("version").asLong(), 70).andExpect(status().isOk()));
        assertThat(segunda.get("version").asLong()).isGreaterThan(primera.get("version").asLong());
        precio(id, "70");
    }

    @Test
    void guardarLuegoDeCambiarSinStockConLaVersionDevueltaNoDa409() throws Exception {
        long id = producto(1, "ABC");
        long versionInicial = unicoProducto().get("version").asLong();

        JsonNode trasSinStock = leer(enviar(put(PRODUCTOS + "/" + id + "/sin-stock"), Map.of("sinStock", true))
                .andExpect(status().isOk()));
        assertThat(trasSinStock.get("version").asLong()).isGreaterThan(versionInicial);

        editar(id, trasSinStock.get("version").asLong(), 80).andExpect(status().isOk());
        precio(id, "80");
    }

    @Test
    void guardarLuegoDeVolverAlPrecioCalculadoConLaVersionDevueltaNoDa409() throws Exception {
        long id = producto(1, "ABC");
        when(descarga.descargar(PRINCIPAL)).thenReturn("codigo,precio\nABC,350\n");
        panel(post(SINCRONIZAR)).andExpect(status().isOk());

        JsonNode manual = leer(editar(id, unicoProducto().get("version").asLong(), 777).andExpect(status().isOk()));
        JsonNode calculado = leer(panel(post(PRODUCTOS + "/" + id + "/precio-calculado")).andExpect(status().isOk()));
        assertThat(calculado.get("version").asLong()).isGreaterThan(manual.get("version").asLong());

        editar(id, calculado.get("version").asLong(), 500).andExpect(status().isOk());
        precio(id, "500");
    }
}
