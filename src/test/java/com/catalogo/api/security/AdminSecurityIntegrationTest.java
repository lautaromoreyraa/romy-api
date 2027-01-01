package com.catalogo.api.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.domain.BusinessConfig;
import com.catalogo.api.domain.Category;
import com.catalogo.api.domain.Product;
import com.catalogo.api.domain.ProductVariant;
import com.catalogo.api.repository.BusinessConfigRepository;
import com.catalogo.api.repository.CategoryRepository;
import com.catalogo.api.repository.ProductRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import com.catalogo.api.fixture.FixtureDeMysql;
import com.catalogo.api.service.jwt.JwtService;
import com.catalogo.api.service.verificacionHumana.VerificacionHumanaService;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@Import(FixtureDeMysql.class)
@SpringBootTest(properties = {
        "app.cors.allowed-origins=https://tienda.test,https://administracion.tienda.test",
        "app.jwt.secret=integration-test-secret-key-at-least-32-bytes-long",
        "app.jwt.expiration-hours=8",
        "app.admin.username=admin",
        "app.admin.password-hash=$2a$10$1lBUFJewmbH3jPlhO7yFEuCRUTSGxf26k7CByJ4HqBvVA2GVdb/xu"
})
@AutoConfigureMockMvc
class AdminSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private VerificacionHumanaService verificacionHumana;

    @Autowired
    private BusinessConfigRepository businessConfigRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtService jwtService;

    @BeforeEach
    void ensureBusinessConfigExists() {
        if (businessConfigRepository.count() == 0) {
            businessConfigRepository.save(BusinessConfig.builder()
                    .name("Test Business")
                    .whatsappNumber("5493624123456")
                    .currency("ARS")
                    .margenPorcentaje(BigDecimal.ZERO)
                    .build());
        }
    }

    @Test
    void aceptaElOrigenDelPanelEnLaAdministracion() throws Exception {
        mockMvc.perform(options("/api/admin/business-config")
                        .header("Origin", "https://administracion.tienda.test")
                        .header("Access-Control-Request-Method", "PUT"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://administracion.tienda.test"));
    }

    @Test
    void publicCatalogEndpoints_workWithoutAnyToken() throws Exception {
        mockMvc.perform(get("/api/config")).andExpect(status().isOk());
        mockMvc.perform(get("/api/categories")).andExpect(status().isOk());
        mockMvc.perform(get("/api/products")).andExpect(status().isOk());
    }

    @Test
    void adminEndpoint_returns401WithConsistentErrorShape_whenNoTokenIsSent() throws Exception {
        mockMvc.perform(put("/api/admin/business-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBusinessConfigBody("Sin token")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void adminEndpoint_returns401WithSameErrorShape_whenTokenIsGarbage() throws Exception {
        mockMvc.perform(put("/api/admin/business-config")
                        .header("Authorization", "Bearer this-is-not-a-real-jwt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBusinessConfigBody("Token inválido")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void login_thenUsingTheRealToken_reachesTheProtectedEndpoint() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"admin","password":"test-password-123","turnstileToken":"turnstile-token"}"""))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String token = body.get("token").asString();

        mockMvc.perform(put("/api/admin/business-config")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBusinessConfigBody("Actualizado con token real")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Actualizado con token real"));
    }

    @Test
    void unTokenBienFirmadoParaOtroUsuarioQueElDelPanelDevuelve401() throws Exception {
        String deOtroUsuario = jwtService.issueToken("usuario-anterior", false).token();

        mockMvc.perform(put("/api/admin/business-config")
                        .header("Authorization", "Bearer " + deOtroUsuario)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBusinessConfigBody("Con el token de otro usuario")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void login_returns401WithGenericMessage_whenPasswordIsWrong() throws Exception {
        mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"admin","password":"wrong-password","turnstileToken":"turnstile-token"}"""))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Usuario o contraseña incorrectos"));
    }

    @Test
    void everyAdminCategoryEndpoint_returns401WithoutAToken() throws Exception {
        String validCategoryBody = """
                {"name": "Postres", "active": true}""";

        mockMvc.perform(get("/api/admin/categories")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validCategoryBody))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/admin/categories/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validCategoryBody))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/admin/categories/1")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/admin/categories/reorder")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderedIds": [1]}"""))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void everyAdminProductEndpoint_returns401WithoutAToken() throws Exception {
        String validProductBody = """
                {"name": "Muzzarella", "price": 8000.00, "categoryId": 1, "active": true,
                 "variants": [{"id": null, "name": "Extra queso", "price": 800.00, "active": true}]}""";

        mockMvc.perform(get("/api/admin/products")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validProductBody))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/admin/products/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validProductBody))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/admin/products/1")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/admin/products/1/sin-stock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sinStock": true}"""))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void cadaEndpointDeLaListaDelProveedorDevuelve401SinToken() throws Exception {
        mockMvc.perform(multipart("/api/admin/lista-del-proveedor")
                        .file(new MockMultipartFile("archivo", "lista.xlsx", "application/octet-stream", new byte[] {1})))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/lista-del-proveedor")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/lista-del-proveedor/importaciones/ultima")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/lista-del-proveedor/cargar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigos": ["33754"], "categoryId": 1}"""))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void laConfiguracionDelPanelDevuelve401SinToken() throws Exception {
        mockMvc.perform(get("/api/admin/business-config")).andExpect(status().isUnauthorized());
    }

    @Test
    void deleteCategory_returns409AndLeavesTheProductIntact_whenCategoryHasAProduct() throws Exception {
        Category category = categoryRepository.save(Category.builder()
                .name("Pizzas con producto")
                .displayOrder(0)
                .active(true)
                .build());

        Product product = Product.builder()
                .category(category)
                .name("Muzzarella")
                .price(new BigDecimal("8000.00"))
                .active(true)
                .displayOrder(0)
                .build();
        product.setVariants(java.util.List.of(
                ProductVariant.builder().product(product).name("Única").price(new BigDecimal("4500.00")).active(true).build()));
        Product savedProduct = productRepository.save(product);

        String token = obtainRealToken();

        mockMvc.perform(delete("/api/admin/categories/" + category.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict"));

        assertThat(categoryRepository.findById(category.getId())).isPresent();
        assertThat(productRepository.findById(savedProduct.getId())).isPresent();
    }

    @Test
    void deleteCategory_returns204_whenCategoryHasNoProducts() throws Exception {
        Category category = categoryRepository.save(Category.builder()
                .name("Vacía, para borrar")
                .displayOrder(99)
                .active(true)
                .build());

        String token = obtainRealToken();

        mockMvc.perform(delete("/api/admin/categories/" + category.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        assertThat(categoryRepository.findById(category.getId())).isEmpty();
    }

    @Test
    void reorderCategories_reassignsDisplayOrderToMatchTheRequestedSequence() throws Exception {
        Category first = categoryRepository.save(Category.builder().name("Reorder A").displayOrder(1000).active(true).build());
        Category second = categoryRepository.save(Category.builder().name("Reorder B").displayOrder(1001).active(true).build());
        Category third = categoryRepository.save(Category.builder().name("Reorder C").displayOrder(1002).active(true).build());

        java.util.List<Long> orderedIds = new java.util.ArrayList<>(java.util.List.of(third.getId(), first.getId(), second.getId()));
        categoryRepository.findAll().stream()
                .map(Category::getId)
                .filter(id -> !orderedIds.contains(id))
                .forEach(orderedIds::add);

        String token = obtainRealToken();
        String body = "{\"orderedIds\": [" + orderedIds.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(",")) + "]}";

        mockMvc.perform(put("/api/admin/categories/reorder")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());

        assertThat(categoryRepository.findById(third.getId()).orElseThrow().getDisplayOrder()).isZero();
        assertThat(categoryRepository.findById(first.getId()).orElseThrow().getDisplayOrder()).isEqualTo(1);
        assertThat(categoryRepository.findById(second.getId()).orElseThrow().getDisplayOrder()).isEqualTo(2);
    }

    @Test
    void reorderCategories_returns400_andChangesNothing_whenOrderedIdsDoNotMatchExistingCategories() throws Exception {
        Category category = categoryRepository.save(Category.builder().name("Sola").displayOrder(0).active(true).build());
        String token = obtainRealToken();

        mockMvc.perform(put("/api/admin/categories/reorder")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderedIds\": [" + category.getId() + ", 999999]}"))
                .andExpect(status().isBadRequest());

        assertThat(categoryRepository.findById(category.getId()).orElseThrow().getDisplayOrder()).isZero();
    }

    private String obtainRealToken() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"admin","password":"test-password-123","turnstileToken":"turnstile-token"}"""))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        return body.get("token").asString();
    }

    private String validBusinessConfigBody(String name) {
        return """
                {
                  "name": "%s",
                  "logoUrl": null,
                  "whatsappNumber": "5493624123456",
                  "currency": "ARS",
                  "margenPorcentaje": 0
                }""".formatted(name);
    }

    private String tokenVencido() {
        return Jwts.builder()
                .subject("admin")
                .expiration(new Date(0))
                .signWith(Keys.hmacShaKeyFor(
                        "integration-test-secret-key-at-least-32-bytes-long".getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    @Test
    void el401DeLaAdministracionSoloLoPuedeLeerElOrigenDelPanel() throws Exception {
        HttpHeaders sinToken = new HttpHeaders();
        HttpHeaders conTokenVencido = new HttpHeaders();
        conTokenVencido.setBearerAuth(tokenVencido());

        for (HttpHeaders autorizacion : java.util.List.of(sinToken, conTokenVencido)) {
            mockMvc.perform(get("/api/admin/products")
                            .headers(autorizacion)
                            .header("Origin", "https://administracion.tienda.test"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string("Access-Control-Allow-Origin", "https://administracion.tienda.test"));

            for (String ajeno : java.util.List.of("https://tienda.test", "https://otro.test")) {
                mockMvc.perform(get("/api/admin/products")
                                .headers(autorizacion)
                                .header("Origin", ajeno))
                        .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
            }
        }
    }

    @Test
    void rechazaElOrigenPublicoEnElLoginYLasRutasProtegidas() throws Exception {
        for (String ruta : java.util.List.of("/api/admin/login", "/api/admin/products")) {
            mockMvc.perform(options(ruta).header("Origin", "https://tienda.test")
                            .header("Access-Control-Request-Method", "POST"))
                    .andExpect(status().isForbidden())
                    .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
        }
    }

    @Test
    void elCatalogoAceptaAmbosOrigenesConfigurados() throws Exception {
        for (String origen : java.util.List.of("https://tienda.test", "https://administracion.tienda.test")) {
            mockMvc.perform(options("/api/products").header("Origin", origen)
                            .header("Access-Control-Request-Method", "GET"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Access-Control-Allow-Origin", origen));
        }
    }
}
