package com.catalogo.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.dto.response.ProductResponse;
import com.catalogo.api.dto.response.ProductVariantResponse;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.service.jwt.JwtService;
import com.catalogo.api.service.product.ProductService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ProductController.class)
@AutoConfigureMockMvc(addFilters = false)
class ProductControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProductService productService;

    @MockitoBean
    private JwtService jwtService;

    @Test
    void getProducts_returns200WithNestedVariants_whenNoCategoryFilter() throws Exception {
        ProductResponse product = new ProductResponse(
                10L, "Muzzarella", "Clásica", "https://img/muzza.png", new BigDecimal("8000.00"), 1L,
                List.of(new ProductVariantResponse(100L, "Extra queso", new BigDecimal("800.00"))), false);
        when(productService.getProducts(isNull())).thenReturn(List.of(product));

        mockMvc.perform(get("/api/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Muzzarella"))
                .andExpect(jsonPath("$[0].price").value(8000.00))
                .andExpect(jsonPath("$[0].variants[0].name").value("Extra queso"))
                .andExpect(jsonPath("$[0].variants[0].price").value(800.00));
    }

    @Test
    void getProducts_filtersByCategoryId_whenProvided() throws Exception {
        when(productService.getProducts(eq(1L))).thenReturn(List.of());

        mockMvc.perform(get("/api/products").param("categoryId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    void getProduct_returns200_whenFound() throws Exception {
        ProductResponse product = new ProductResponse(
                10L, "Muzzarella", "Clásica", "https://img/muzza.png", new BigDecimal("8000.00"), 1L,
                List.of(new ProductVariantResponse(100L, "Extra queso", new BigDecimal("800.00"))), false);
        when(productService.getProduct(10L)).thenReturn(product);

        mockMvc.perform(get("/api/products/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Muzzarella"));
    }

    @Test
    void getProduct_returns404_whenNotFound() throws Exception {
        when(productService.getProduct(99L)).thenThrow(new ResourceNotFoundException("Product not found: 99"));

        mockMvc.perform(get("/api/products/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Not Found"));
    }

    @Test
    void elDetalleDelCatalogoPublicoNoExponeElCodigoDelProveedor() throws Exception {
        when(productService.getProduct(10L)).thenReturn(new ProductResponse(
                10L, "Muzzarella", null, null, new BigDecimal("8000.00"), 1L, List.of(), false));

        String cuerpo = mockMvc.perform(get("/api/products/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").doesNotExist())
                .andExpect(jsonPath("$.codigo").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        assertThat(cuerpo).doesNotContain("PIZ-01");
    }

    @Test
    void elListadoDelCatalogoPublicoNoExponeElCodigoDelProveedor() throws Exception {
        when(productService.getProducts(isNull())).thenReturn(List.of(new ProductResponse(
                10L, "Muzzarella", null, null, new BigDecimal("8000.00"), 1L, List.of(), false)));

        String cuerpo = mockMvc.perform(get("/api/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").doesNotExist())
                .andExpect(jsonPath("$[0].codigo").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        assertThat(cuerpo).doesNotContain("PIZ-01");
    }

    @Test
    void elCatalogoPublicoExponeSinStockEnElListado() throws Exception {
        when(productService.getProducts(isNull())).thenReturn(List.of(
                new ProductResponse(10L, "Muzzarella", null, null, new BigDecimal("8000.00"), 1L, List.of(), true),
                new ProductResponse(11L, "Fugazza", null, null, new BigDecimal("8500.00"), 1L, List.of(), false)));

        mockMvc.perform(get("/api/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].sinStock").value(true))
                .andExpect(jsonPath("$[1].sinStock").value(false));
    }

    @Test
    void elDetalleDelCatalogoPublicoExponeSinStock() throws Exception {
        when(productService.getProduct(10L)).thenReturn(new ProductResponse(
                10L, "Muzzarella", null, null, new BigDecimal("8000.00"), 1L, List.of(), true));

        mockMvc.perform(get("/api/products/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sinStock").value(true));
    }
}
