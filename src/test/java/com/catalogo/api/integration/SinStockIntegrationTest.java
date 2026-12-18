package com.catalogo.api.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.domain.Category;
import com.catalogo.api.domain.Product;
import com.catalogo.api.domain.ProductVariant;
import com.catalogo.api.fixture.FixtureDeMysql;
import com.catalogo.api.repository.CategoryRepository;
import com.catalogo.api.repository.ProductRepository;
import com.catalogo.api.service.verificacionHumana.VerificacionHumanaService;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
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
class SinStockIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private VerificacionHumanaService verificacionHumana;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MySQLContainer<?> mysql;

    private Category categoria;
    private String token;

    @BeforeEach
    void setUp() throws Exception {
        categoria = categoryRepository.save(Category.builder()
                .name("Sin stock " + System.nanoTime())
                .displayOrder(0)
                .active(true)
                .build());
        token = obtenerToken();
    }

    @Test
    void laMigracionV10SeAplico() {
        Integer aplicadas = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '10' AND success = 1",
                Integer.class);

        assertThat(aplicadas).isEqualTo(1);
    }

    @Test
    void laColumnaSinStockEsBooleanaNoNulaYPorDefectoFalse() {
        Map<String, Object> columna = jdbcTemplate.queryForMap("""
                SELECT COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT
                FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'product' AND COLUMN_NAME = 'sin_stock'
                """);

        assertThat(String.valueOf(columna.get("COLUMN_TYPE"))).isEqualToIgnoringCase("tinyint(1)");
        assertThat(String.valueOf(columna.get("IS_NULLABLE"))).isEqualTo("NO");
        assertThat(String.valueOf(columna.get("COLUMN_DEFAULT"))).isEqualTo("0");
    }

    @Test
    void losProductosQueExistianAntesDeLaMigracionQuedanConStock() throws Exception {
        String esquema = "migracion_v10_" + System.nanoTime();
        String raiz = "jdbc:mysql://" + mysql.getHost() + ":" + mysql.getMappedPort(3306);
        String parametros = "?useSSL=false&allowPublicKeyRetrieval=true";
        try (Connection conexion = DriverManager.getConnection(raiz + "/" + parametros, "root", mysql.getPassword());
                Statement sentencia = conexion.createStatement()) {
            sentencia.execute("CREATE DATABASE " + esquema);
        }
        String url = raiz + "/" + esquema + parametros;

        try {
            Flyway.configure().dataSource(url, "root", mysql.getPassword())
                    .locations("classpath:db/migration").target("9").load().migrate();
            try (Connection conexion = DriverManager.getConnection(url, "root", mysql.getPassword());
                    Statement sentencia = conexion.createStatement()) {
                sentencia.execute("INSERT INTO category (name, display_order, active) VALUES ('Librería', 0, TRUE)");
                sentencia.execute("INSERT INTO product (category_id, name, price, active, display_order) "
                        + "SELECT id, 'Cuaderno', 2000.00, TRUE, 0 FROM category");
                sentencia.execute("INSERT INTO product (category_id, name, price, active, display_order) "
                        + "SELECT id, 'Lápiz', 300.00, FALSE, 1 FROM category");
            }

            Flyway.configure().dataSource(url, "root", mysql.getPassword())
                    .locations("classpath:db/migration").target("10").load().migrate();

            try (Connection conexion = DriverManager.getConnection(url, "root", mysql.getPassword());
                    Statement sentencia = conexion.createStatement();
                    ResultSet filas = sentencia.executeQuery("SELECT COUNT(*), SUM(sin_stock = FALSE) FROM product")) {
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
    void elCatalogoPublicoSigueMostrandoLosProductosSinStockYLosMarca() throws Exception {
        Product agotado = guardar("Agotado", true);
        Product disponible = guardar("Disponible", false);

        MvcResult listado = mockMvc.perform(get("/api/products").param("categoryId", String.valueOf(categoria.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn();

        JsonNode productos = objectMapper.readTree(listado.getResponse().getContentAsString());
        assertThat(sinStockDe(productos, agotado.getId())).isTrue();
        assertThat(sinStockDe(productos, disponible.getId())).isFalse();
    }

    @Test
    void elDetalleDelCatalogoPublicoDevuelveUnProductoSinStockConSuMarca() throws Exception {
        Product agotado = guardar("Agotado", true);

        mockMvc.perform(get("/api/products/" + agotado.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(agotado.getId()))
                .andExpect(jsonPath("$.sinStock").value(true));
    }

    @Test
    void elListadoDelPanelExponeSinStock() throws Exception {
        Product agotado = guardar("Agotado", true);

        MvcResult listado = mockMvc.perform(get("/api/admin/products").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode productos = objectMapper.readTree(listado.getResponse().getContentAsString());
        assertThat(sinStockDe(productos, agotado.getId())).isTrue();
    }

    @Test
    void elInterruptorMarcaSinStockLoGuardaYNoTocaNingunOtroCampo() throws Exception {
        String codigo = "INT-" + System.nanoTime();
        long id = idDe(crear(cuerpo("Cuaderno", codigo, null)).andExpect(status().isCreated()).andReturn());
        Product antes = productRepository.findByIdWithVariants(id).orElseThrow();

        interruptor(id, "{\"sinStock\": true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.sinStock").value(true))
                .andExpect(jsonPath("$.code").value(codigo))
                .andExpect(jsonPath("$.name").value("Cuaderno"))
                .andExpect(jsonPath("$.price").value(2000.00))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.variants.length()").value(1))
                .andExpect(jsonPath("$.variants[0].name").value("Tapa dura"))
                .andExpect(jsonPath("$.variants[0].price").value(500.00));

        Product despues = productRepository.findByIdWithVariants(id).orElseThrow();
        assertThat(despues.isSinStock()).isTrue();
        assertThat(despues.getCode()).isEqualTo(antes.getCode());
        assertThat(despues.getName()).isEqualTo(antes.getName());
        assertThat(despues.getDescription()).isEqualTo(antes.getDescription());
        assertThat(despues.getImageUrl()).isEqualTo(antes.getImageUrl());
        assertThat(despues.getPrice()).isEqualByComparingTo(antes.getPrice());
        assertThat(despues.isActive()).isEqualTo(antes.isActive());
        assertThat(despues.getDisplayOrder()).isEqualTo(antes.getDisplayOrder());
        assertThat(despues.getCategory().getId()).isEqualTo(antes.getCategory().getId());
        assertThat(despues.getVariants()).hasSize(1);
        assertThat(despues.getVariants().get(0).getId()).isEqualTo(antes.getVariants().get(0).getId());
        assertThat(despues.getVariants().get(0).getName()).isEqualTo("Tapa dura");
        assertThat(despues.getVariants().get(0).getPrice()).isEqualByComparingTo("500.00");
        assertThat(despues.getVariants().get(0).isActive()).isTrue();
    }

    @Test
    void elInterruptorLeDevuelveElStockAUnProducto() throws Exception {
        Product agotado = guardar("Agotado", true);

        interruptor(agotado.getId(), "{\"sinStock\": false}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sinStock").value(false));

        assertThat(productRepository.findById(agotado.getId()).orElseThrow().isSinStock()).isFalse();
    }

    @Test
    void elInterruptorSinElCampoSinStockDevuelve400YNoCambiaNada() throws Exception {
        Product agotado = guardar("Agotado", true);

        interruptor(agotado.getId(), "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        assertThat(productRepository.findById(agotado.getId()).orElseThrow().isSinStock()).isTrue();
    }

    @Test
    void elInterruptorConSinStockNullDevuelve400YNoCambiaNada() throws Exception {
        Product disponible = guardar("Disponible", false);

        interruptor(disponible.getId(), "{\"sinStock\": null}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        assertThat(productRepository.findById(disponible.getId()).orElseThrow().isSinStock()).isFalse();
    }

    @Test
    void elInterruptorSobreUnProductoInexistenteDevuelve404() throws Exception {
        interruptor(999_999_999L, "{\"sinStock\": true}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void elInterruptorSinTokenDevuelve401YNoCambiaNada() throws Exception {
        Product disponible = guardar("Disponible", false);

        mockMvc.perform(put("/api/admin/products/" + disponible.getId() + "/sin-stock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sinStock\": true}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));

        assertThat(productRepository.findById(disponible.getId()).orElseThrow().isSinStock()).isFalse();
    }

    @Test
    void crearUnProductoSinMandarSinStockLoGuardaConStock() throws Exception {
        long id = idDe(crear(cuerpo("Cuaderno", null, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sinStock").value(false))
                .andReturn());

        assertThat(productRepository.findById(id).orElseThrow().isSinStock()).isFalse();
    }

    @Test
    void crearUnProductoMarcadoSinStockLoGuardaSinStock() throws Exception {
        long id = idDe(crear(cuerpo("Cuaderno", null, true))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sinStock").value(true))
                .andReturn());

        assertThat(productRepository.findById(id).orElseThrow().isSinStock()).isTrue();
    }

    @Test
    void editarDesdeUnClienteQueNoMandaSinStockNoLeDevuelveElStockAlProducto() throws Exception {
        long id = idDe(crear(cuerpo("Cuaderno", null, null)).andExpect(status().isCreated()).andReturn());
        interruptor(id, "{\"sinStock\": true}").andExpect(status().isOk());

        editar(id, cuerpo("Cuaderno tapa dura", null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Cuaderno tapa dura"))
                .andExpect(jsonPath("$.sinStock").value(true));

        assertThat(productRepository.findById(id).orElseThrow().isSinStock()).isTrue();
    }

    @Test
    void editarConSinStockFalseLeDevuelveElStockAlProducto() throws Exception {
        long id = idDe(crear(cuerpo("Cuaderno", null, true)).andExpect(status().isCreated()).andReturn());

        editar(id, cuerpo("Cuaderno", null, false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sinStock").value(false));

        assertThat(productRepository.findById(id).orElseThrow().isSinStock()).isFalse();
    }

    @Test
    void editarConSinStockTrueMarcaElProductoSinStock() throws Exception {
        long id = idDe(crear(cuerpo("Cuaderno", null, null)).andExpect(status().isCreated()).andReturn());

        editar(id, cuerpo("Cuaderno", null, true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sinStock").value(true));

        assertThat(productRepository.findById(id).orElseThrow().isSinStock()).isTrue();
    }

    private Product guardar(String nombre, boolean sinStock) {
        Product producto = Product.builder()
                .category(categoria)
                .name(nombre + " " + System.nanoTime())
                .price(new BigDecimal("1000.00"))
                .active(true)
                .sinStock(sinStock)
                .displayOrder(0)
                .build();
        List<ProductVariant> variantes = new ArrayList<>();
        variantes.add(ProductVariant.builder().product(producto).name("Extra").price(new BigDecimal("100.00")).active(true).build());
        producto.setVariants(variantes);
        return productRepository.save(producto);
    }

    private static Boolean sinStockDe(JsonNode productos, Long id) {
        for (JsonNode producto : productos) {
            if (producto.get("id").asLong() == id) {
                return producto.get("sinStock").asBoolean();
            }
        }
        throw new AssertionError("El producto " + id + " no está en la respuesta");
    }

    private String cuerpo(String nombre, String codigo, Boolean sinStock) {
        String campoSinStock = sinStock == null ? "" : ",\n  \"sinStock\": " + sinStock;
        return """
                {
                  "code": %s,
                  "name": "%s",
                  "description": "Rayado",
                  "price": 2000.00,
                  "categoryId": %d,
                  "active": true,
                  "variants": [{"id": null, "name": "Tapa dura", "price": 500.00, "active": true}]%s
                }""".formatted(codigo == null ? "null" : "\"" + codigo + "\"", nombre, categoria.getId(), campoSinStock);
    }

    private ResultActions crear(String cuerpo) throws Exception {
        return mockMvc.perform(post("/api/admin/products")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    private ResultActions editar(long id, String cuerpo) throws Exception {
        return mockMvc.perform(put("/api/admin/products/" + id)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    private ResultActions interruptor(long id, String cuerpo) throws Exception {
        return mockMvc.perform(put("/api/admin/products/" + id + "/sin-stock")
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
