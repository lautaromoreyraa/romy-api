package com.catalogo.api.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.dto.response.AdminProductResponse;
import com.catalogo.api.dto.response.AdminProductVariantResponse;
import com.catalogo.api.exception.InvalidReferenceException;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.service.jwt.JwtService;
import com.catalogo.api.service.product.ProductService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * addFilters = false: controller/validation/GlobalExceptionHandler wiring
 * only -- the real security filter chain (401s, the CORS preflight) is
 * covered by the *IntegrationTest classes.
 */
@WebMvcTest(AdminProductController.class)
@AutoConfigureMockMvc(addFilters = false)
class AdminProductControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProductService productService;

    @MockitoBean
    private JwtService jwtService;

    private static final String VALID_BODY = """
            {
              "name": "Muzzarella",
              "description": "Clásica",
              "imageUrl": null,
              "price": 8000.00,
              "categoryId": 1,
              "active": true,
              "variants": [
                {"id": null, "name": "Extra queso", "price": 800.00, "active": true}
              ]
            }""";

    @Test
    void getProducts_returns200WithList() throws Exception {
        when(productService.getAllProductsForAdmin()).thenReturn(List.of(
                new AdminProductResponse(1L, "Muzzarella", null, null, new BigDecimal("8000.00"), 1L, true, 0,
                        List.of(new AdminProductVariantResponse(100L, "Extra queso", new BigDecimal("800.00"), true)))));

        mockMvc.perform(get("/api/admin/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Muzzarella"));
    }

    @Test
    void createProduct_returns201_whenPayloadIsValid() throws Exception {
        when(productService.createProduct(any())).thenReturn(new AdminProductResponse(
                10L, "Muzzarella", "Clásica", null, new BigDecimal("8000.00"), 1L, true, 0,
                List.of(new AdminProductVariantResponse(100L, "Extra queso", new BigDecimal("800.00"), true))));

        mockMvc.perform(post("/api/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.variants[0].name").value("Extra queso"));
    }

    /**
     * Variants are optional now: an empty array (or the key absent
     * entirely) must succeed, not 400 -- the opposite of the old
     * @NotEmpty-backed invariant from Fase 3c.
     */
    @Test
    void createProduct_returns201_whenVariantsArrayIsEmpty() throws Exception {
        when(productService.createProduct(any())).thenReturn(new AdminProductResponse(
                11L, "Gaseosa", null, null, new BigDecimal("2200.00"), 1L, true, 0, List.of()));

        String body = """
                {
                  "name": "Gaseosa",
                  "price": 2200.00,
                  "categoryId": 1,
                  "active": true,
                  "variants": []
                }""";

        mockMvc.perform(post("/api/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.variants").isEmpty());
    }

    @Test
    void createProduct_returns201_whenVariantsFieldIsAbsent() throws Exception {
        when(productService.createProduct(any())).thenReturn(new AdminProductResponse(
                12L, "Gaseosa", null, null, new BigDecimal("2200.00"), 1L, true, 0, List.of()));

        String body = """
                {"name": "Gaseosa", "price": 2200.00, "categoryId": 1, "active": true}""";

        mockMvc.perform(post("/api/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());
    }

    @Test
    void createProduct_returns400_whenPriceIsAbsent() throws Exception {
        String body = """
                {"name": "Gaseosa", "categoryId": 1, "active": true, "variants": []}""";

        mockMvc.perform(post("/api/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.price").exists());
    }

    @Test
    void createProduct_returns400_whenPriceIsNegative() throws Exception {
        String body = VALID_BODY.replace("\"price\": 8000.00", "\"price\": -1");

        mockMvc.perform(post("/api/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.price").exists());
    }

    /**
     * Not in the original plan -- found by hand while manually verifying
     * the InvalidReferenceException case: a stray malformed byte in a
     * request body threw HttpMessageNotReadableException, which fell
     * through to the generic Exception handler and returned 500 instead of
     * 400. See GlobalExceptionHandler.handleUnreadableBody.
     */
    @Test
    void createProduct_returns400NotServerError_whenRequestBodyIsMalformedJson() throws Exception {
        mockMvc.perform(post("/api/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{this is not valid json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Bad Request"));
    }

    @Test
    void createProduct_returns400_whenCategoryDoesNotExist() throws Exception {
        when(productService.createProduct(any()))
                .thenThrow(new InvalidReferenceException("Category not found: 999"));

        mockMvc.perform(post("/api/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Bad Request"));
    }

    @Test
    void createProduct_returns400_whenVariantPriceIsNotPositive() throws Exception {
        String body = VALID_BODY.replace("800.00", "0");

        mockMvc.perform(post("/api/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors").exists());
    }

    @Test
    void updateProduct_returns200_whenFound() throws Exception {
        when(productService.updateProduct(eq(1L), any())).thenReturn(new AdminProductResponse(
                1L, "Muzzarella", "Clásica", null, new BigDecimal("8000.00"), 1L, true, 0,
                List.of(new AdminProductVariantResponse(100L, "Extra queso", new BigDecimal("800.00"), true))));

        mockMvc.perform(put("/api/admin/products/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Muzzarella"));
    }

    @Test
    void updateProduct_returns404_whenNotFound() throws Exception {
        when(productService.updateProduct(eq(99L), any()))
                .thenThrow(new ResourceNotFoundException("Product not found: 99"));

        mockMvc.perform(put("/api/admin/products/99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteProduct_returns204() throws Exception {
        mockMvc.perform(delete("/api/admin/products/1"))
                .andExpect(status().isNoContent());
    }

    @Test
    void deleteProduct_returns404_whenNotFound() throws Exception {
        org.mockito.Mockito.doThrow(new ResourceNotFoundException("Product not found: 99"))
                .when(productService).deleteProduct(99L);

        mockMvc.perform(delete("/api/admin/products/99"))
                .andExpect(status().isNotFound());
    }
}
