package com.catalogo.api.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import com.catalogo.api.fixture.FixtureDeMysql;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Full application context, real SecurityFilterChain -- unlike the
 * @WebMvcTest(addFilters = false) controller tests, this is the one that
 * actually proves the JWT mechanism works end to end:
 *  - public catalog GETs stay open with no token
 *  - a missing/garbage token on /api/admin/** gets THIS app's ErrorResponse
 *    shape (via AdminAuthenticationEntryPoint), not Spring Security's
 *    default 401 page
 *  - a real login issues a real token that a real admin request can use
 *  - bad credentials at login produce the same 401 shape, with no hint of
 *    which field (username vs password) was wrong
 */
@Import(FixtureDeMysql.class)
@SpringBootTest(properties = {
        "app.jwt.secret=integration-test-secret-key-at-least-32-bytes-long",
        "app.jwt.expiration-hours=8",
        "app.admin.username=admin",
        // bcrypt hash of "test-password-123" -- test fixture only, not a real secret.
        "app.admin.password-hash=$2a$10$1lBUFJewmbH3jPlhO7yFEuCRUTSGxf26k7CByJ4HqBvVA2GVdb/xu"
})
@AutoConfigureMockMvc
class AdminSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BusinessConfigRepository businessConfigRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void ensureBusinessConfigExists() {
        if (businessConfigRepository.count() == 0) {
            businessConfigRepository.save(BusinessConfig.builder()
                    .name("Test Business")
                    .whatsappNumber("5493624123456")
                    .currency("ARS")
                    .build());
        }
    }

    /**
     * Regression test: curl (and every other manual check in this test
     * class) skips the browser's CORS preflight entirely, so a rule that
     * blocks OPTIONS requests looks fine from curl and from every other
     * test here while silently breaking every real cross-origin call in an
     * actual browser. Caught by hand during Fase 3a browser verification.
     */
    @Test
    void corsPreflight_isAllowed_forAProtectedAdminEndpoint() throws Exception {
        mockMvc.perform(options("/api/admin/business-config")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "PUT"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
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
                                {"username":"admin","password":"test-password-123"}"""))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String token = body.get("token").asText();

        mockMvc.perform(put("/api/admin/business-config")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBusinessConfigBody("Actualizado con token real")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Actualizado con token real"));
    }

    @Test
    void login_returns401WithGenericMessage_whenPasswordIsWrong() throws Exception {
        mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"admin","password":"wrong-password"}"""))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Usuario o contraseña incorrectos"));
    }

    /**
     * The 3a guard was only ever exercised against /api/admin/business-config
     * -- confirming it also covers the new /api/admin/categories endpoints
     * (every verb) is exactly the kind of thing that's easy to assume and
     * not actually verify.
     */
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
    }

    /**
     * The real case, not the empty one: a category that actually has a
     * product assigned. Confirms both halves -- the conflict is reported,
     * AND the product survives the rejected delete untouched.
     */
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

    /**
     * This suite runs against the real dev database (no @Transactional
     * rollback, no isolated schema), so other categories always exist
     * alongside the three created here. The request therefore carries the
     * COMPLETE current id set -- exactly what a real admin client must send
     * -- with the three new ones placed first, and only their relative
     * order is asserted.
     */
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
                                {"username":"admin","password":"test-password-123"}"""))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        return body.get("token").asText();
    }

    private String validBusinessConfigBody(String name) {
        return """
                {
                  "name": "%s",
                  "logoUrl": null,
                  "whatsappNumber": "5493624123456",
                  "currency": "ARS"
                }""".formatted(name);
    }
}
