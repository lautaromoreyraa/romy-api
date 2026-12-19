package com.catalogo.api.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.domain.Category;
import com.catalogo.api.domain.Product;
import com.catalogo.api.fixture.FixtureDeMysql;
import com.catalogo.api.service.verificacionHumana.VerificacionHumanaService;
import com.catalogo.api.repository.CategoryRepository;
import com.catalogo.api.repository.ProductRepository;
import com.catalogo.api.repository.ProveedorRepository;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.MySQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Import(FixtureDeMysql.class)
@SpringBootTest(properties = {
        "app.jwt.secret=integration-test-secret-key-at-least-32-bytes-long",
        "app.jwt.expiration-hours=8",
        "app.admin.username=admin",
        "app.admin.password-hash=$2a$10$1lBUFJewmbH3jPlhO7yFEuCRUTSGxf26k7CByJ4HqBvVA2GVdb/xu"
})
@AutoConfigureMockMvc
class CodigoDeProductoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private VerificacionHumanaService verificacionHumana;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProveedorRepository proveedorRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MySQLContainer<?> mysql;

    private Long categoryId;
    private String token;

    @BeforeEach
    void setUp() throws Exception {
        categoryId = categoryRepository.save(Category.builder()
                .name("Códigos " + System.nanoTime())
                .displayOrder(0)
                .active(true)
                .build()).getId();
        token = obtenerToken();
    }

    @Test
    void laMigracionV7SeAplico() {
        Integer aplicadas = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '7' AND script = 'V7__add_product_code.sql' AND success = 1",
                Integer.class);

        assertThat(aplicadas).isEqualTo(1);
    }

    @Test
    void laColumnaCodeEsVarcharDeCincuentaYAceptaNull() {
        Map<String, Object> columna = jdbcTemplate.queryForMap("""
                SELECT DATA_TYPE, CHARACTER_MAXIMUM_LENGTH, IS_NULLABLE
                FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'product' AND COLUMN_NAME = 'code'
                """);

        assertThat(String.valueOf(columna.get("DATA_TYPE"))).isEqualToIgnoringCase("varchar");
        assertThat(((Number) columna.get("CHARACTER_MAXIMUM_LENGTH")).intValue()).isEqualTo(50);
        assertThat(String.valueOf(columna.get("IS_NULLABLE"))).isEqualTo("YES");
    }

    @Test
    void elCodigoEsUnicoDentroDeCadaProveedor() {
        Integer indicesUnicos = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM information_schema.STATISTICS s
                WHERE s.TABLE_SCHEMA = DATABASE() AND s.TABLE_NAME = 'product' AND s.NON_UNIQUE = 0
                  AND s.COLUMN_NAME = 'code'
                  AND EXISTS (SELECT 1 FROM information_schema.STATISTICS o
                       WHERE o.TABLE_SCHEMA = s.TABLE_SCHEMA AND o.TABLE_NAME = s.TABLE_NAME
                         AND o.INDEX_NAME = s.INDEX_NAME AND o.COLUMN_NAME = 'proveedor_id')
                  AND (SELECT COUNT(*) FROM information_schema.STATISTICS o
                       WHERE o.TABLE_SCHEMA = s.TABLE_SCHEMA AND o.TABLE_NAME = s.TABLE_NAME
                         AND o.INDEX_NAME = s.INDEX_NAME) = 2
                """, Integer.class);

        assertThat(indicesUnicos).isGreaterThanOrEqualTo(1);
    }

    @Test
    void losProductosQueExistianAntesDeLaMigracionQuedanConCodigoNull() throws Exception {
        String esquema = "migracion_v7_" + System.nanoTime();
        String raiz = "jdbc:mysql://" + mysql.getHost() + ":" + mysql.getMappedPort(3306);
        String parametros = "?useSSL=false&allowPublicKeyRetrieval=true";
        try (Connection conexion = DriverManager.getConnection(raiz + "/" + parametros, "root", mysql.getPassword());
                Statement sentencia = conexion.createStatement()) {
            sentencia.execute("CREATE DATABASE " + esquema);
        }
        String url = raiz + "/" + esquema + parametros;

        try {
            Flyway.configure().dataSource(url, "root", mysql.getPassword())
                    .locations("classpath:db/migration").target("6").load().migrate();
            try (Connection conexion = DriverManager.getConnection(url, "root", mysql.getPassword());
                    Statement sentencia = conexion.createStatement()) {
                sentencia.execute("INSERT INTO category (name, display_order, active) VALUES ('Pizzas', 0, TRUE)");
                sentencia.execute("INSERT INTO product (category_id, name, price, active, display_order) "
                        + "SELECT id, 'Muzzarella', 8000.00, TRUE, 0 FROM category");
                sentencia.execute("INSERT INTO product (category_id, name, price, active, display_order) "
                        + "SELECT id, 'Fugazza', 8500.00, TRUE, 1 FROM category");
            }

            Flyway.configure().dataSource(url, "root", mysql.getPassword())
                    .locations("classpath:db/migration").target("7").load().migrate();

            try (Connection conexion = DriverManager.getConnection(url, "root", mysql.getPassword());
                    Statement sentencia = conexion.createStatement();
                    ResultSet filas = sentencia.executeQuery("SELECT COUNT(*), SUM(code IS NULL) FROM product")) {
                filas.next();
                assertThat(filas.getInt(1)).isEqualTo(2);
                assertThat(filas.getInt(2)).isEqualTo(2);
            }
        } finally {
            try (Connection conexion = DriverManager.getConnection(raiz + "/" + parametros, "root", mysql.getPassword());
                    Statement sentencia = conexion.createStatement()) {
                sentencia.execute("DROP DATABASE " + esquema);
            }
        }
    }

    @Test
    void laBaseRechazaDosProductosConElMismoCodigoEnElMismoProveedor() {
        String repetido = "UNI-" + System.nanoTime();
        productRepository.saveAndFlush(producto("Muzzarella", repetido));

        assertThatThrownBy(() -> productRepository.saveAndFlush(producto("Otra muzzarella", repetido)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void laBaseAceptaVariosProductosSinCodigo() {
        productRepository.saveAndFlush(producto("Sin código uno", null));
        productRepository.saveAndFlush(producto("Sin código dos", null));

        assertThat(productRepository.findAll()).filteredOn(p -> p.getName().startsWith("Sin código")).hasSizeGreaterThanOrEqualTo(2);
    }

    @Test
    void crearUnProductoConElCodigoDeOtroSinDistinguirMayusculasDevuelve409() throws Exception {
        String codigo = "DUP-" + System.nanoTime();
        crear(cuerpo("Muzzarella", codigo)).andExpect(status().isCreated());
        long antes = productRepository.count();

        crear(cuerpo("Otra muzzarella", "  " + codigo.toLowerCase() + " "))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict"));

        assertThat(productRepository.count()).isEqualTo(antes);
    }

    @Test
    void actualizarUnProductoConElCodigoDeOtroDevuelve409YNoLoCambia() throws Exception {
        String primero = "PRI-" + System.nanoTime();
        String segundo = "SEG-" + System.nanoTime();
        crear(cuerpo("Muzzarella", primero)).andExpect(status().isCreated());
        long idSegundo = idDe(crear(cuerpo("Fugazza", segundo)).andExpect(status().isCreated()).andReturn());

        mockMvc.perform(put("/api/admin/products/" + idSegundo)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("Fugazza", primero)))
                .andExpect(status().isConflict());

        assertThat(productRepository.findById(idSegundo).orElseThrow().getCode()).isEqualTo(segundo);
    }

    @Test
    void actualizarUnProductoConservandoSuCodigoDevuelve200() throws Exception {
        String codigo = "PRO-" + System.nanoTime();
        long id = idDe(crear(cuerpo("Muzzarella", codigo)).andExpect(status().isCreated()).andReturn());

        mockMvc.perform(put("/api/admin/products/" + id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("Muzzarella grande", codigo)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Muzzarella grande"))
                .andExpect(jsonPath("$.code").value(codigo));
    }

    @Test
    void elCodigoSeGuardaRecortadoYSeExponeEnLaRespuesta() throws Exception {
        String codigo = "REC-" + System.nanoTime();

        long id = idDe(crear(cuerpo("Muzzarella", "   " + codigo + "  "))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(codigo))
                .andReturn());

        assertThat(productRepository.findById(id).orElseThrow().getCode()).isEqualTo(codigo);
    }

    @Test
    void dosProductosConCodigoEnBlancoNoChocanPorqueSeGuardanComoNull() throws Exception {
        long primero = idDe(crear(cuerpo("Gaseosa", "   ")).andExpect(status().isCreated()).andReturn());
        long segundo = idDe(crear(cuerpo("Agua", "")).andExpect(status().isCreated()).andReturn());

        assertThat(productRepository.findById(primero).orElseThrow().getCode()).isNull();
        assertThat(productRepository.findById(segundo).orElseThrow().getCode()).isNull();
    }

    @Test
    void sincronizarSinPlanillaConfiguradaDevuelve409ConElMensajeDelSpec() throws Exception {
        mockMvc.perform(post("/api/admin/precios/sincronizar")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("La planilla de precios no está configurada"));
    }

    @Test
    void sincronizarSinTokenDevuelve401() throws Exception {
        mockMvc.perform(post("/api/admin/precios/sincronizar"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void elCatalogoPublicoSigueAndandoSinPlanillaConfigurada() throws Exception {
        crear(cuerpo("Visible", "VIS-" + System.nanoTime())).andExpect(status().isCreated());

        mockMvc.perform(get("/api/products"))
                .andExpect(status().isOk());
    }

    @Test
    void elCatalogoPublicoNoExponeElCodigoDelProveedorNiEnElListadoNiEnElDetalle() throws Exception {
        String codigo = "PRV-" + System.nanoTime();
        long id = idDe(crear(cuerpo("Cuaderno del proveedor", codigo)).andExpect(status().isCreated()).andReturn());

        String listado = mockMvc.perform(get("/api/products"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode delListado = null;
        for (JsonNode producto : objectMapper.readTree(listado)) {
            if (producto.get("id").asLong() == id) {
                delListado = producto;
            }
        }
        assertThat(delListado).isNotNull();
        assertThat(delListado.has("code")).isFalse();
        assertThat(delListado.has("codigo")).isFalse();
        assertThat(listado).doesNotContain(codigo);

        String detalle = mockMvc.perform(get("/api/products/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").doesNotExist())
                .andExpect(jsonPath("$.codigo").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        assertThat(detalle).doesNotContain(codigo);
    }

    @Test
    void elPanelSigueMostrandoElCodigoDelProveedor() throws Exception {
        String codigo = "PNL-" + System.nanoTime();
        long id = idDe(crear(cuerpo("Cuaderno del panel", codigo)).andExpect(status().isCreated()).andReturn());

        JsonNode listado = objectMapper.readTree(mockMvc.perform(get("/api/admin/products")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        JsonNode delPanel = null;
        for (JsonNode producto : listado) {
            if (producto.get("id").asLong() == id) {
                delPanel = producto;
            }
        }
        assertThat(delPanel).isNotNull();
        assertThat(delPanel.get("code").asString()).isEqualTo(codigo);
    }

    private Product producto(String nombre, String codigo) {
        return Product.builder()
                .category(categoryRepository.findById(categoryId).orElseThrow())
                .code(codigo)
                .proveedor(proveedorRepository.findById(1L).orElseThrow())
                .name(nombre)
                .price(new BigDecimal("8000.00"))
                .active(true)
                .displayOrder(0)
                .build();
    }

    private String cuerpo(String nombre, String codigo) {
        return """
                {
                  "code": %s,
                  "name": "%s",
                  "price": 8000.00,
                  "categoryId": %d,
                  "active": true,
                  "variants": []
                }""".formatted(codigo == null ? "null" : "\"" + codigo + "\"", nombre, categoryId);
    }

    private ResultActions crear(String cuerpo) throws Exception {
        return mockMvc.perform(post("/api/admin/products")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    private long idDe(MvcResult resultado) throws Exception {
        JsonNode cuerpo = objectMapper.readTree(resultado.getResponse().getContentAsString());
        return cuerpo.get("id").asLong();
    }

    private String obtenerToken() throws Exception {
        MvcResult login = mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"admin","password":"test-password-123","turnstileToken":"turnstile-token"}"""))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(login.getResponse().getContentAsString()).get("token").asText();
    }
}
