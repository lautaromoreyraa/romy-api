package com.catalogo.api.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.domain.Category;
import com.catalogo.api.domain.Product;
import com.catalogo.api.repository.ProveedorRepository;
import com.catalogo.api.domain.ProductVariant;
import com.catalogo.api.fixture.FixtureDeMysql;
import com.catalogo.api.service.verificacionHumana.VerificacionHumanaService;
import com.catalogo.api.repository.CategoryRepository;
import com.catalogo.api.repository.ProductRepository;
import com.catalogo.api.service.precio.DescargaDePlanillaService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.ObjectMapper;

@Import(FixtureDeMysql.class)
@SpringBootTest(properties = {
        "app.jwt.secret=integration-test-secret-key-at-least-32-bytes-long",
        "app.jwt.expiration-hours=8",
        "app.admin.username=admin",
        "app.admin.password-hash=$2a$10$1lBUFJewmbH3jPlhO7yFEuCRUTSGxf26k7CByJ4HqBvVA2GVdb/xu",
        "app.precios.url=" + SincronizacionDePreciosIntegrationTest.URL_DE_LA_PLANILLA,
        "app.precios.vigencia=5m"
})
@AutoConfigureMockMvc
class SincronizacionDePreciosIntegrationTest {

    @Autowired
    private ProveedorRepository proveedores;

    static final String URL_DE_LA_PLANILLA = "https://127.0.0.1:1/planilla-secreta-xyz/pub?output=csv";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private VerificacionHumanaService verificacionHumana;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoSpyBean
    private DescargaDePlanillaService descarga;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate sql;

    private Category categoria;
    private String token;
    private String sufijo;

    @BeforeEach
    void setUp() throws Exception {
        sql.update("UPDATE business_config SET margen_porcentaje=0");
        sql.update("UPDATE proveedor SET url_de_planilla=? WHERE id=1", URL_DE_LA_PLANILLA);
        categoria = categoryRepository.save(Category.builder()
                .name("Sincronización " + System.nanoTime())
                .displayOrder(0)
                .active(true)
                .build());
        sufijo = String.valueOf(System.nanoTime());
        token = obtenerToken();
    }

    @Test
    void sincronizarActualizaLosPreciosEnLaBaseYDevuelveElResumen() throws Exception {
        Product muzza = guardar("Muzzarella", "MUZ-" + sufijo, "8000.00");
        Product fugazza = guardar("Fugazza", "FUG-" + sufijo, "8500.00");
        Product sinCodigo = guardar("Sin código", null, "100.00");
        doReturn("""
                Producto,Código,Precio
                Muzzarella,muz-%1$s,"$ 8.800,00"
                Fugazza,FUG-%1$s,"$ 8.500,00"
                Calzone,CAL-%1$s,"$ 9.000,00"
                Napolitana,,"$ 9.100,00"
                """.formatted(sufijo)).when(descarga).descargar(anyString());

        mockMvc.perform(post("/api/admin/precios/sincronizar")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].actualizados").value(1))
                .andExpect(jsonPath("$[0].sinCambios").value(1))
                .andExpect(jsonPath("$[0].codigosSinProducto.length()").value(1))
                .andExpect(jsonPath("$[0].codigosSinProducto[0]").value("CAL-" + sufijo))
                .andExpect(jsonPath("$[0].filasInvalidas.length()").value(1))
                .andExpect(jsonPath("$[0].filasInvalidas[0]").value(5));

        assertThat(precioDe(muzza)).isEqualByComparingTo("8800.00");
        assertThat(precioDe(fugazza)).isEqualByComparingTo("8500.00");
        assertThat(precioDe(sinCodigo)).isEqualByComparingTo("100.00");
    }

    @Test
    void sincronizarNoTocaLasVariantes() throws Exception {
        Product muzza = guardar("Muzzarella", "VAR-" + sufijo, "8000.00");
        doReturn("codigo,precio\nVAR-%s,9000\n".formatted(sufijo)).when(descarga).descargar(anyString());

        mockMvc.perform(post("/api/admin/precios/sincronizar")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        Product recargado = productRepository.findByIdWithVariants(muzza.getId()).orElseThrow();
        assertThat(recargado.getPrice()).isEqualByComparingTo("9000.00");
        assertThat(recargado.getVariants()).hasSize(1);
        assertThat(recargado.getVariants().get(0).getPrice()).isEqualByComparingTo("800.00");
    }

    @Test
    void siLaDescargaFallaDevuelve502SinMostrarLaUrlYNoCambiaNingunPrecio() throws Exception {
        Product muzza = guardar("Muzzarella", "ERR-" + sufijo, "8000.00");

        MvcResult resultado = mockMvc.perform(post("/api/admin/precios/sincronizar")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.status").value(502))
                .andExpect(jsonPath("$.message").value(not(containsString("planilla-secreta-xyz"))))
                .andExpect(jsonPath("$.message").value(not(containsString("127.0.0.1"))))
                .andReturn();

        assertThat(resultado.getResponse().getContentAsString()).doesNotContain(URL_DE_LA_PLANILLA);
        assertThat(precioDe(muzza)).isEqualByComparingTo("8000.00");
    }

    @Test
    void siLaPlanillaNoTieneLasColumnasDevuelve502YNoCambiaNingunPrecio() throws Exception {
        Product muzza = guardar("Muzzarella", "COL-" + sufijo, "8000.00");
        doReturn("producto,importe\nCOL-%s,9000\n".formatted(sufijo)).when(descarga).descargar(anyString());

        MvcResult resultado = mockMvc.perform(post("/api/admin/precios/sincronizar")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadGateway())
                .andReturn();

        assertThat(resultado.getResponse().getContentAsString()).doesNotContain("planilla-secreta-xyz");
        assertThat(precioDe(muzza)).isEqualByComparingTo("8000.00");
    }

    @Test
    void sincronizarSinTokenDevuelve401YNoDescarga() throws Exception {
        Product muzza = guardar("Muzzarella", "TOK-" + sufijo, "8000.00");
        doReturn("codigo,precio\nTOK-%s,9000\n".formatted(sufijo)).when(descarga).descargar(anyString());

        mockMvc.perform(post("/api/admin/precios/sincronizar"))
                .andExpect(status().isUnauthorized());

        assertThat(precioDe(muzza)).isEqualByComparingTo("8000.00");
    }

    @Test
    void laSincronizacionManualDescargaFueraDeLaTransaccion() throws Exception {
        Product muzza = guardar("Muzzarella", "TX-" + sufijo, "8000.00");
        AtomicBoolean activaSinProveedor = new AtomicBoolean(true);
        AtomicBoolean activaConProveedor = new AtomicBoolean(true);
        doAnswer(llamada -> {
            activaSinProveedor.set(TransactionSynchronizationManager.isActualTransactionActive());
            return "codigo,precio\nTX-%s,9000\n".formatted(sufijo);
        }).doAnswer(llamada -> {
            activaConProveedor.set(TransactionSynchronizationManager.isActualTransactionActive());
            return "codigo,precio\nTX-%s,9500\n".formatted(sufijo);
        }).when(descarga).descargar(anyString());

        mockMvc.perform(post("/api/admin/precios/sincronizar")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        assertThat(activaSinProveedor.get()).isFalse();
        assertThat(precioDe(muzza)).isEqualByComparingTo("9000.00");

        mockMvc.perform(post("/api/admin/precios/sincronizar")
                        .param("proveedorId", "1")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        assertThat(activaConProveedor.get()).isFalse();
        assertThat(precioDe(muzza)).isEqualByComparingTo("9500.00");
    }

    private Product guardar(String nombre, String codigo, String precio) {
        Product producto = Product.builder()
                .category(categoria)
                .proveedor(proveedores.findById(1L).orElseThrow())
                .code(codigo)
                .name(nombre)
                .price(new BigDecimal(precio))
                .active(true)
                .displayOrder(0)
                .build();
        List<ProductVariant> variantes = new ArrayList<>();
        variantes.add(ProductVariant.builder().product(producto).name("Extra queso").price(new BigDecimal("800.00")).active(true).build());
        producto.setVariants(variantes);
        return productRepository.save(producto);
    }

    private BigDecimal precioDe(Product producto) {
        return productRepository.findById(producto.getId()).orElseThrow().getPrice();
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
