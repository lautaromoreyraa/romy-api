package com.catalogo.api.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.domain.Category;
import com.catalogo.api.domain.Product;
import com.catalogo.api.domain.ProductVariant;
import com.catalogo.api.repository.CategoryRepository;
import com.catalogo.api.repository.ProductRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import com.catalogo.api.fixture.FixtureDeMysql;
import com.catalogo.api.service.verificacionHumana.VerificacionHumanaService;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@Import(FixtureDeMysql.class)
@SpringBootTest(properties = {
        "app.jwt.secret=integration-test-secret-key-at-least-32-bytes-long",
        "app.jwt.expiration-hours=8",
        "app.admin.username=admin",
        "app.admin.password-hash=$2a$10$1lBUFJewmbH3jPlhO7yFEuCRUTSGxf26k7CByJ4HqBvVA2GVdb/xu"
})
@AutoConfigureMockMvc
class AdminProductReconciliationIntegrationTest {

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

    private Long categoryId;
    private String token;

    @BeforeEach
    void setUp() throws Exception {
        Category category = categoryRepository.save(Category.builder()
                .name("Librería test " + System.nanoTime())
                .displayOrder(0)
                .active(true)
                .build());
        categoryId = category.getId();
        token = obtainRealToken();
    }

    @Test
    void reconciliation_updatesExistingVariant_addsNewOne_removesOmittedOne_inOnePayload() throws Exception {
        String createBody = """
                {
                  "name": "Cuaderno",
                  "price": 2100.00,
                  "categoryId": %d,
                  "active": true,
                  "variants": [
                    {"id": null, "name": "A4", "price": 3200.00, "active": true},
                    {"id": null, "name": "A5", "price": 2100.00, "active": true}
                  ]
                }""".formatted(categoryId);

        MvcResult createResult = mockMvc.perform(post("/api/admin/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode created = objectMapper.readTree(createResult.getResponse().getContentAsString());
        long productId = created.get("id").asLong();
        long a4Id = -1;
        long a5Id = -1;
        for (JsonNode variant : created.get("variants")) {
            if (variant.get("name").asString().equals("A4")) {
                a4Id = variant.get("id").asLong();
            }
            if (variant.get("name").asString().equals("A5")) {
                a5Id = variant.get("id").asLong();
            }
        }
        assertThat(a4Id).isNotEqualTo(-1);
        assertThat(a5Id).isNotEqualTo(-1);
        final long finalA4Id = a4Id;
        final long finalA5Id = a5Id;

        String updateBody = """
                {
                  "name": "Cuaderno",
                  "price": 2100.00,
                  "categoryId": %d,
                  "active": true,
                  "variants": [
                    {"id": %d, "name": "A4 actualizado", "price": 3500.00, "active": true},
                    {"id": null, "name": "Oficio", "price": 3600.00, "active": true}
                  ]
                }""".formatted(categoryId, a4Id);

        mockMvc.perform(put("/api/admin/products/" + productId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variants.length()").value(2));

        Product reloaded = productRepository.findByIdWithVariants(productId).orElseThrow();
        List<ProductVariant> variants = reloaded.getVariants();

        assertThat(variants).hasSize(2);

        ProductVariant updatedA4 = variants.stream()
                .filter(v -> v.getId().equals(finalA4Id))
                .findFirst()
                .orElseThrow(() -> new AssertionError("A4's id was not preserved by the update"));
        assertThat(updatedA4.getName()).isEqualTo("A4 actualizado");
        assertThat(updatedA4.getPrice()).isEqualByComparingTo("3500.00");

        assertThat(variants).noneMatch(v -> v.getId().equals(finalA5Id));
        assertThat(variants).noneMatch(v -> v.getName().equals("A5"));

        ProductVariant newVariant = variants.stream()
                .filter(v -> v.getName().equals("Oficio"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("The new variant was not created"));
        assertThat(newVariant.getId()).isNotEqualTo(finalA5Id);
    }

    @Test
    void updateProduct_succeedsAndRemovesEveryVariant_whenVariantsArrayIsEmpty() throws Exception {
        Product existing = createProductDirectly("Fugazzeta", List.of(
                ProductVariant.builder().name("Extra queso").price(new BigDecimal("800.00")).active(true).build()));

        String updateBody = """
                {
                  "name": "Fugazzeta",
                  "price": 8500.00,
                  "categoryId": %d,
                  "active": true,
                  "variants": []
                }""".formatted(categoryId);

        mockMvc.perform(put("/api/admin/products/" + existing.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variants").isEmpty());

        Product reloaded = productRepository.findByIdWithVariants(existing.getId()).orElseThrow();
        assertThat(reloaded.getVariants()).isEmpty();
    }

    @Test
    void createProduct_returns400AndCreatesNothing_whenCategoryIdDoesNotExist() throws Exception {
        long productCountBefore = productRepository.count();

        String body = """
                {
                  "name": "Producto fantasma",
                  "price": 10.00,
                  "categoryId": 999999,
                  "active": true,
                  "variants": [{"id": null, "name": "Extra", "price": 10.00, "active": true}]
                }""";

        mockMvc.perform(post("/api/admin/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Bad Request"));

        assertThat(productRepository.count()).isEqualTo(productCountBefore);
        assertThat(productRepository.findAllWithVariantsForAdmin())
                .noneMatch(p -> p.getName().equals("Producto fantasma"));
    }

    private Product createProductDirectly(String name, List<ProductVariant> variants) {
        Category category = categoryRepository.findById(categoryId).orElseThrow();
        Product product = Product.builder()
                .category(category)
                .name(name)
                .price(new BigDecimal("8500.00"))
                .active(true)
                .displayOrder(0)
                .build();
        List<ProductVariant> mutableVariants = new ArrayList<>(variants);
        mutableVariants.forEach(v -> v.setProduct(product));
        product.setVariants(mutableVariants);
        return productRepository.save(product);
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
}
