package com.catalogo.api.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.exception.PlanillaDePreciosException;
import com.catalogo.api.fixture.FixtureDeMysql;
import com.catalogo.api.service.precio.DescargaDePlanillaService;
import com.catalogo.api.service.precio.SincronizacionDePreciosService;
import com.catalogo.api.service.precio.impl.DescargaDePlanillaServiceImpl;
import com.catalogo.api.service.verificacionHumana.VerificacionHumanaService;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Import(FixtureDeMysql.class)
@SpringBootTest(properties = {
        "app.precios.url=https://127.0.0.1/lista",
        "app.precios.vigencia=0s",
        "app.jwt.secret=integration-test-secret-key-at-least-32-bytes-long",
        "app.jwt.expiration-hours=8",
        "app.admin.username=admin",
        "app.admin.password-hash=$2a$10$1lBUFJewmbH3jPlhO7yFEuCRUTSGxf26k7CByJ4HqBvVA2GVdb/xu"
})
@AutoConfigureMockMvc
class PreciosPorProveedorIntegrationTest {

    private static final String PROVEEDORES = "/api/admin/proveedores";
    private static final String PRODUCTOS = "/api/admin/products";
    private static final String SINCRONIZAR = "/api/admin/precios/sincronizar";
    private static final String PRINCIPAL = "https://127.0.0.1/lista";
    private static final String CSV = "https://otro.test/lista";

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
        sql.update("DELETE FROM proveedor WHERE id<>1");
        sql.update("UPDATE proveedor SET url_de_planilla=? WHERE id=1", PRINCIPAL);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void devuelve502SinExponerLaDireccionInternaDelPanelODelEntorno(boolean panelConfigurado) throws Exception {
        String url = panelConfigurado ? "https://10.0.0.1/privada" : PRINCIPAL;
        long proveedor = panelConfigurado ? crear("Otro", url, null) : 1L;
        var cliente = org.mockito.Mockito.mock(java.net.http.HttpClient.class);
        var real = new DescargaDePlanillaServiceImpl();
        org.springframework.test.util.ReflectionTestUtils.setField(real, "cliente", cliente);
        when(descarga.descargar(url)).thenAnswer(invocacion -> real.descargar(url));

        var respuesta = panel(post(SINCRONIZAR).param("proveedorId", String.valueOf(proveedor)))
                .andExpect(status().isBadGateway());
        assertThat(respuesta.andReturn().getResponse().getContentAsString())
                .doesNotContain(url, java.net.URI.create(url).getHost());
        org.mockito.Mockito.verify(descarga).descargar(url);
        org.mockito.Mockito.verifyNoInteractions(cliente);
    }

    @Test
    void sincronizaLosDemasYDevuelveElErrorDelProveedorQueFallo() throws Exception {
        long otro = crear("Zeta", CSV, null);
        long a = producto(1, "ABC");
        long b = producto(otro, "ABC");
        when(descarga.descargar(PRINCIPAL)).thenThrow(new PlanillaDePreciosException("Descarga fallida"));
        when(descarga.descargar(CSV)).thenReturn("codigo,precio\nABC,380\n");

        var resultado = leer(panel(post(SINCRONIZAR)).andExpect(status().isOk()));
        assertThat(resultado.size()).isEqualTo(2);
        assertThat(resultado.findValues("proveedorId").stream().map(nodo -> nodo.asLong()).toList())
                .containsExactlyInAnyOrder(1L, otro);
        for (JsonNode fila : resultado) {
            if (fila.get("proveedorId").asLong() == 1) {
                assertThat(fila.path("error").asString("")).isNotBlank();
            } else {
                assertThat(fila.get("actualizados").asInt()).isOne();
            }
        }
        precio(a, "50");
        precio(b, "532");
    }

    @Test
    void devuelve502YConservaLosPreciosCuandoFallanTodasLasPlanillas() throws Exception {
        long otro = crear("Otro", CSV, null);
        long a = producto(1, "ABC");
        long b = producto(otro, "ABC");
        when(descarga.descargar(PRINCIPAL)).thenThrow(new PlanillaDePreciosException("Descarga fallida"));
        when(descarga.descargar(CSV)).thenThrow(new org.springframework.dao.DataIntegrityViolationException("Falló la escritura"));

        var respuesta = panel(post(SINCRONIZAR)).andExpect(status().isBadGateway());
        assertThat(respuesta.andReturn().getResponse().getContentAsString()).doesNotContain(PRINCIPAL, CSV);
        org.mockito.Mockito.verify(descarga).descargar(PRINCIPAL);
        org.mockito.Mockito.verify(descarga).descargar(CSV);
        precio(a, "50");
        precio(b, "50");
    }

    @Test
    void revierteLaPrimeraEscrituraCuandoFallaLaSegunda() throws Exception {
        long a = producto(1, "AAA");
        long b = producto(1, "BBB");
        when(descarga.descargar(PRINCIPAL)).thenReturn("codigo,precio\nAAA,300\nBBB,400\n");
        sql.execute("CREATE TABLE escrituras_de_prueba (id INT PRIMARY KEY)");
        try {
            sql.execute("""
                    CREATE TRIGGER fallo_en_segunda_escritura BEFORE UPDATE ON product FOR EACH ROW
                    BEGIN
                        IF NEW.price <> OLD.price THEN
                            INSERT INTO escrituras_de_prueba VALUES (1);
                        END IF;
                    END
                    """);
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> precios.sincronizar(1L))
                    .hasRootCauseInstanceOf(java.sql.SQLIntegrityConstraintViolationException.class);
            precio(a, "50");
            precio(b, "50");
        } finally {
            sql.execute("DROP TRIGGER IF EXISTS fallo_en_segunda_escritura");
            sql.execute("DROP TABLE escrituras_de_prueba");
        }
    }

    @Test
    void alCrearYEditarSinProveedorAsignaElPrincipalConOSinCodigo() throws Exception {
        var manual = Map.of("categoryId", categoria, "name", "Manual", "price", 50, "active", true);
        var conCodigo = new java.util.HashMap<String, Object>(manual);
        conCodigo.put("code", "ABC");
        long a = leer(enviar(post(PRODUCTOS), conCodigo).andExpect(status().isCreated())).get("id").asLong();
        long b = leer(enviar(post(PRODUCTOS), manual).andExpect(status().isCreated())).get("id").asLong();
        assertThat(proveedor(a)).isEqualTo(1L);
        assertThat(proveedor(b)).isOne();

        enviar(put(PRODUCTOS + "/" + a), manual).andExpect(status().isOk());
        assertThat(proveedor(a)).isOne();
        enviar(put(PRODUCTOS + "/" + b), conCodigo).andExpect(status().isOk());
        assertThat(proveedor(b)).isEqualTo(1L);
    }

    private Long proveedor(long id) {
        return sql.queryForObject("SELECT proveedor_id FROM product WHERE id=?", Long.class, id);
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
}
