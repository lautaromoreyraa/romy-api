package com.catalogo.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.dto.request.ProductRequest;
import com.catalogo.api.dto.response.AdminProductResponse;
import com.catalogo.api.dto.response.AdminProductVariantResponse;
import com.catalogo.api.exception.ConflictException;
import com.catalogo.api.exception.InvalidReferenceException;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.service.jwt.JwtService;
import com.catalogo.api.service.product.ProductService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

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
                new AdminProductResponse(1L, null, "Muzzarella", null, null, new BigDecimal("8000.00"), 1L, true, 0,
                        List.of(new AdminProductVariantResponse(100L, "Extra queso", new BigDecimal("800.00"), true)), false)));

        mockMvc.perform(get("/api/admin/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Muzzarella"));
    }

    @Test
    void createProduct_returns201_whenPayloadIsValid() throws Exception {
        when(productService.createProduct(any())).thenReturn(new AdminProductResponse(
                10L, null, "Muzzarella", "Clásica", null, new BigDecimal("8000.00"), 1L, true, 0,
                List.of(new AdminProductVariantResponse(100L, "Extra queso", new BigDecimal("800.00"), true)), false));

        mockMvc.perform(post("/api/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.variants[0].name").value("Extra queso"));
    }

    @Test
    void createProduct_returns201_whenVariantsArrayIsEmpty() throws Exception {
        when(productService.createProduct(any())).thenReturn(new AdminProductResponse(
                11L, null, "Gaseosa", null, null, new BigDecimal("2200.00"), 1L, true, 0, List.of(), false));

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
                12L, null, "Gaseosa", null, null, new BigDecimal("2200.00"), 1L, true, 0, List.of(), false));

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
                1L, null, "Muzzarella", "Clásica", null, new BigDecimal("8000.00"), 1L, true, 0,
                List.of(new AdminProductVariantResponse(100L, "Extra queso", new BigDecimal("800.00"), true)), false));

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

    private static String conCodigo(String codigo) {
        return VALID_BODY.replace("\"name\": \"Muzzarella\"", "\"code\": \"" + codigo + "\",\n  \"name\": \"Muzzarella\"");
    }

    @Test
    void crearUnProductoAceptaUnCodigoDeCincuentaCaracteres() throws Exception {
        when(productService.createProduct(any())).thenReturn(new AdminProductResponse(
                10L, "A".repeat(50), "Muzzarella", "Clásica", null, new BigDecimal("8000.00"), 1L, true, 0, List.of(), false));

        mockMvc.perform(post("/api/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(conCodigo("A".repeat(50))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("A".repeat(50)));

        ArgumentCaptor<ProductRequest> pedido = ArgumentCaptor.forClass(ProductRequest.class);
        verify(productService).createProduct(pedido.capture());
        assertThat(pedido.getValue().code()).isEqualTo("A".repeat(50));
    }

    @Test
    void crearUnProductoConUnCodigoDeMasDeCincuentaCaracteresDevuelve400() throws Exception {
        mockMvc.perform(post("/api/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(conCodigo("A".repeat(51))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.code").exists());
    }

    @Test
    void actualizarUnProductoConUnCodigoDeMasDeCincuentaCaracteresDevuelve400() throws Exception {
        mockMvc.perform(put("/api/admin/products/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(conCodigo("A".repeat(51))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.code").exists());
    }

    @Test
    void elCodigoEsOpcionalEnElPedido() throws Exception {
        when(productService.createProduct(any())).thenReturn(new AdminProductResponse(
                10L, null, "Muzzarella", "Clásica", null, new BigDecimal("8000.00"), 1L, true, 0, List.of(), false));

        mockMvc.perform(post("/api/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isCreated());

        ArgumentCaptor<ProductRequest> pedido = ArgumentCaptor.forClass(ProductRequest.class);
        verify(productService).createProduct(pedido.capture());
        assertThat(pedido.getValue().code()).isNull();
    }

    @Test
    void crearUnProductoConUnCodigoRepetidoDevuelve409() throws Exception {
        when(productService.createProduct(any())).thenThrow(new ConflictException("El código PIZ-01 ya lo tiene otro producto"));

        mockMvc.perform(post("/api/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(conCodigo("PIZ-01")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict"));
    }

    @Test
    void elListadoDeAdministracionExponeElCodigo() throws Exception {
        when(productService.getAllProductsForAdmin()).thenReturn(List.of(
                new AdminProductResponse(1L, "PIZ-01", "Muzzarella", null, null, new BigDecimal("8000.00"), 1L, true, 0, List.of(), false),
                new AdminProductResponse(2L, null, "Fugazza", null, null, new BigDecimal("8500.00"), 1L, true, 1, List.of(), false)));

        mockMvc.perform(get("/api/admin/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("PIZ-01"))
                .andExpect(jsonPath("$[1].code").value(nullValue()));
    }

    @Test
    void elInterruptorMarcaUnProductoSinStockYDevuelveElProductoActualizado() throws Exception {
        when(productService.cambiarSinStock(1L, true)).thenReturn(new AdminProductResponse(
                1L, "PIZ-01", "Muzzarella", null, null, new BigDecimal("8000.00"), 1L, true, 0, List.of(), true));

        mockMvc.perform(put("/api/admin/products/1/sin-stock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sinStock": true}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.price").value(8000.00))
                .andExpect(jsonPath("$.sinStock").value(true));

        verify(productService).cambiarSinStock(1L, true);
    }

    @Test
    void elInterruptorDevuelveElStockAUnProducto() throws Exception {
        when(productService.cambiarSinStock(1L, false)).thenReturn(new AdminProductResponse(
                1L, null, "Muzzarella", null, null, new BigDecimal("8000.00"), 1L, true, 0, List.of(), false));

        mockMvc.perform(put("/api/admin/products/1/sin-stock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sinStock": false}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sinStock").value(false));

        verify(productService).cambiarSinStock(1L, false);
    }

    @Test
    void elInterruptorSinElCampoSinStockDevuelve400YNoLlamaAlServicio() throws Exception {
        mockMvc.perform(put("/api/admin/products/1/sin-stock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verify(productService, never()).cambiarSinStock(any(), anyBoolean());
    }

    @Test
    void elInterruptorConSinStockNullDevuelve400YNoLlamaAlServicio() throws Exception {
        mockMvc.perform(put("/api/admin/products/1/sin-stock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sinStock": null}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verify(productService, never()).cambiarSinStock(any(), anyBoolean());
    }

    @Test
    void elInterruptorSobreUnProductoInexistenteDevuelve404() throws Exception {
        when(productService.cambiarSinStock(99L, true))
                .thenThrow(new ResourceNotFoundException("Product not found: 99"));

        mockMvc.perform(put("/api/admin/products/99/sin-stock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sinStock": true}"""))
                .andExpect(status().isNotFound());
    }

    @Test
    void elListadoDeAdministracionExponeSinStock() throws Exception {
        when(productService.getAllProductsForAdmin()).thenReturn(List.of(
                new AdminProductResponse(1L, null, "Muzzarella", null, null, new BigDecimal("8000.00"), 1L, true, 0, List.of(), true),
                new AdminProductResponse(2L, null, "Fugazza", null, null, new BigDecimal("8500.00"), 1L, true, 1, List.of(), false)));

        mockMvc.perform(get("/api/admin/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sinStock").value(true))
                .andExpect(jsonPath("$[1].sinStock").value(false));
    }

    @Test
    void crearUnProductoLePasaAlServicioElSinStockDelPedido() throws Exception {
        when(productService.createProduct(any())).thenReturn(new AdminProductResponse(
                10L, null, "Muzzarella", "Clásica", null, new BigDecimal("8000.00"), 1L, true, 0, List.of(), true));

        mockMvc.perform(post("/api/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY.replace("\"active\": true,", "\"active\": true, \"sinStock\": true,")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sinStock").value(true));

        ArgumentCaptor<ProductRequest> pedido = ArgumentCaptor.forClass(ProductRequest.class);
        verify(productService).createProduct(pedido.capture());
        assertThat(pedido.getValue().sinStock()).isTrue();
    }

    @Test
    void elSinStockEsOpcionalEnElPedidoDelFormularioYLlegaNullSiNoSeManda() throws Exception {
        when(productService.updateProduct(eq(1L), any())).thenReturn(new AdminProductResponse(
                1L, null, "Muzzarella", "Clásica", null, new BigDecimal("8000.00"), 1L, true, 0, List.of(), true));

        mockMvc.perform(put("/api/admin/products/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isOk());

        ArgumentCaptor<ProductRequest> pedido = ArgumentCaptor.forClass(ProductRequest.class);
        verify(productService).updateProduct(eq(1L), pedido.capture());
        assertThat(pedido.getValue().sinStock()).isNull();
    }
}
