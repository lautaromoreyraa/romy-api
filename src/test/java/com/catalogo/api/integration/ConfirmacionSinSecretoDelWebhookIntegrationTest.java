package com.catalogo.api.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.domain.Category;
import com.catalogo.api.domain.Product;
import com.catalogo.api.fixture.FixtureDeMysql;
import com.catalogo.api.repository.CategoryRepository;
import com.catalogo.api.repository.ProductRepository;
import com.catalogo.api.service.verificacionHumana.VerificacionHumanaService;
import com.catalogo.api.service.aviso.AvisoService;
import java.math.BigDecimal;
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
import tools.jackson.databind.ObjectMapper;

@Import(FixtureDeMysql.class)
@SpringBootTest(properties = {
        "app.jwt.secret=integration-test-secret-key-at-least-32-bytes-long",
        "app.jwt.expiration-hours=8",
        "app.admin.username=admin",
        "app.admin.password-hash=$2a$10$1lBUFJewmbH3jPlhO7yFEuCRUTSGxf26k7CByJ4HqBvVA2GVdb/xu",
        "app.mercadopago.api-url=http://127.0.0.1:9",
        "app.mercadopago.access-token=token-de-prueba",
        "app.mercadopago.webhook-secret="
})
@AutoConfigureMockMvc
class ConfirmacionSinSecretoDelWebhookIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private VerificacionHumanaService verificacionHumana;

    @MockitoBean
    private AvisoService avisos;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void conTokenDeMercadoPagoPeroSinSecretoDelWebhookConfirmarDaElMismoConflictoQueSinTokenYElPedidoSigueNuevo()
            throws Exception {
        String token = obtenerToken();
        long numero = crearPedido();
        Long lineaId = jdbcTemplate.queryForObject(
                "SELECT id FROM linea_de_pedido WHERE pedido_numero = ?", Long.class, numero);

        mockMvc.perform(post("/api/admin/pedidos/" + numero + "/confirmar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lineas\":[{\"lineaId\":" + lineaId + ",\"cantidad\":1}],\"costoDeEnvio\":null}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Mercado Pago no está configurado"));

        String estado = jdbcTemplate.queryForObject("SELECT estado FROM pedido WHERE numero = ?", String.class, numero);
        assertThat(estado).isEqualTo("NUEVO");
    }

    private long crearPedido() throws Exception {
        Category categoria = categoryRepository.save(Category.builder()
                .name("Sin secreto " + System.nanoTime())
                .displayOrder(0)
                .active(true)
                .build());
        Product cuaderno = productRepository.save(Product.builder()
                .category(categoria)
                .name("Cuaderno Rivadavia")
                .price(new BigDecimal("4300.00"))
                .active(true)
                .displayOrder(0)
                .build());
        MvcResult creado = mockMvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content("""
                        {"turnstileToken":"t","nombre":"Valentina","telefono":"3624632790","formaDeEntrega":"RETIRO",
                         "lineas":[{"productoId":%d,"varianteIds":[],"cantidad":1}]}
                        """.formatted(cuaderno.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(creado.getResponse().getContentAsString()).get("numero").asLong();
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
