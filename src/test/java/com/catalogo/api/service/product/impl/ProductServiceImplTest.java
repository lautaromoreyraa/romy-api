package com.catalogo.api.service.product.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.catalogo.api.dto.request.ProductRequest;
import com.catalogo.api.dto.request.ProductVariantRequest;
import com.catalogo.api.dto.response.AdminProductResponse;
import com.catalogo.api.dto.response.AdminProductVariantResponse;
import com.catalogo.api.dto.response.ProductResponse;
import com.catalogo.api.domain.Category;
import com.catalogo.api.domain.Product;
import com.catalogo.api.domain.Proveedor;
import com.catalogo.api.domain.ProductVariant;
import com.catalogo.api.exception.ConflictException;
import com.catalogo.api.exception.InvalidReferenceException;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.mapper.product.impl.ProductMapperImpl;
import com.catalogo.api.repository.CategoryRepository;
import com.catalogo.api.repository.ProductRepository;
import com.catalogo.api.repository.ProveedorRepository;
import com.catalogo.api.service.precio.SincronizacionDePreciosService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProductServiceImplTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private SincronizacionDePreciosService sincronizacionDePreciosService;

    @Mock
    private ProveedorRepository proveedores;

    private ProductServiceImpl productService;

    private static final Category PIZZAS = Category.builder().id(1L).name("Pizzas").displayOrder(0).active(true).build();
    private static final Category LIBRERIA = Category.builder().id(2L).name("Librería").displayOrder(1).active(true).build();

    @BeforeEach
    void setUp() {
        productService = new ProductServiceImpl(productRepository, categoryRepository, new ProductMapperImpl(), sincronizacionDePreciosService, proveedores);
    }

    @Test
    void asignaElProveedorElegidoAlCrearElProductoDelPanel() {
        var proveedor = Proveedor.builder().id(4L).nombre("Norte").build();
        var solicitud = new tools.jackson.databind.ObjectMapper().readValue("""
                {"name":"Papel","code":"ABC","price":15,"categoryId":2,"active":true,"proveedorId":4}
                """, ProductRequest.class);
        when(proveedores.findById(4L)).thenReturn(Optional.of(proveedor));
        when(categoryRepository.findById(2L)).thenReturn(Optional.of(LIBRERIA));
        when(productRepository.save(any(Product.class))).thenAnswer(llamada -> llamada.getArgument(0));

        var respuesta = productService.createProduct(solicitud);

        var guardado = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(guardado.capture());
        assertThat(guardado.getValue().getProveedor().getId()).isEqualTo(4L);
        assertThat(respuesta.proveedorId()).isEqualTo(4L);
        assertThat(respuesta.proveedorNombre()).isEqualTo("Norte");
    }

    @Test
    void getProducts_includesOnlyActiveVariants_whenProductHasMixedVariants() {
        Product muzzarella = Product.builder()
                .id(10L)
                .category(PIZZAS)
                .name("Muzzarella")
                .price(new BigDecimal("8000.00"))
                .active(true)
                .displayOrder(0)
                .build();
        muzzarella.setVariants(List.of(
                ProductVariant.builder().id(100L).product(muzzarella).name("Extra queso").price(new BigDecimal("800.00")).active(true).build(),
                ProductVariant.builder().id(101L).product(muzzarella).name("Discontinuada").price(new BigDecimal("400.00")).active(false).build()));
        when(productRepository.findActiveWithVariants(null)).thenReturn(List.of(muzzarella));

        List<ProductResponse> result = productService.getProducts(null);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).price()).isEqualByComparingTo("8000.00");
        assertThat(result.get(0).variants()).hasSize(1);
        assertThat(result.get(0).variants().get(0).name()).isEqualTo("Extra queso");
        assertThat(muzzarella.getVariants()).hasSize(2);
    }

    @Test
    void getProducts_stillIncludesProduct_whenEveryVariantIsInactive() {
        Product product = Product.builder()
                .id(11L)
                .category(PIZZAS)
                .name("Especial de temporada")
                .price(new BigDecimal("5000.00"))
                .active(true)
                .displayOrder(1)
                .build();
        product.setVariants(List.of(
                ProductVariant.builder().id(102L).product(product).name("Topping fuera de stock").price(new BigDecimal("500.00")).active(false).build()));
        when(productRepository.findActiveWithVariants(1L)).thenReturn(List.of(product));

        List<ProductResponse> result = productService.getProducts(1L);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).variants()).isEmpty();
    }

    @Test
    void getProducts_includesProduct_whenItHasNoVariantsAtAll() {
        Product product = Product.builder()
                .id(12L).category(PIZZAS).name("Gaseosa").price(new BigDecimal("2200.00")).active(true).displayOrder(0).build();
        when(productRepository.findActiveWithVariants(null)).thenReturn(List.of(product));

        List<ProductResponse> result = productService.getProducts(null);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).variants()).isEmpty();
    }

    @Test
    void getProduct_returnsProductWithVariants_whenFound() {
        Product product = Product.builder().id(20L).category(PIZZAS).name("Fugazzeta").price(new BigDecimal("8500.00")).active(true).displayOrder(0).build();
        product.setVariants(List.of(
                ProductVariant.builder().id(200L).product(product).name("Extra queso").price(new BigDecimal("800.00")).active(true).build()));
        when(productRepository.findActiveByIdWithVariants(20L)).thenReturn(Optional.of(product));

        ProductResponse result = productService.getProduct(20L);

        assertThat(result.name()).isEqualTo("Fugazzeta");
        assertThat(result.price()).isEqualByComparingTo("8500.00");
        assertThat(result.categoryId()).isEqualTo(1L);
        assertThat(result.variants()).hasSize(1);
    }

    @Test
    void getProduct_throwsResourceNotFound_whenProductDoesNotExist() {
        when(productRepository.findActiveByIdWithVariants(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.getProduct(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getProduct_returnsIt_evenWhenEveryVariantIsInactive() {
        Product product = Product.builder().id(21L).category(PIZZAS).name("Sin toppings disponibles").price(BigDecimal.TEN).active(true).displayOrder(0).build();
        product.setVariants(List.of(
                ProductVariant.builder().id(210L).product(product).name("Topping").price(BigDecimal.ONE).active(false).build()));
        when(productRepository.findActiveByIdWithVariants(21L)).thenReturn(Optional.of(product));

        ProductResponse result = productService.getProduct(21L);

        assertThat(result.variants()).isEmpty();
    }


    @Test
    void createProduct_savesProductWithVariants_whenCategoryExists() {
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> {
            Product toSave = invocation.getArgument(0);
            toSave.setId(50L);
            long nextVariantId = 500L;
            for (ProductVariant variant : toSave.getVariants()) {
                variant.setId(nextVariantId++);
            }
            return toSave;
        });

        ProductRequest request = new ProductRequest(
                null, "Napolitana", "Con albahaca", null, new BigDecimal("9000.00"), 1L, true,
                List.of(new ProductVariantRequest(null, "Extra queso", new BigDecimal("800.00"), true)), null);

        AdminProductResponse response = productService.createProduct(request);

        assertThat(response.id()).isEqualTo(50L);
        assertThat(response.price()).isEqualByComparingTo("9000.00");
        assertThat(response.variants()).hasSize(1);
        assertThat(response.variants().get(0).name()).isEqualTo("Extra queso");
    }

    @Test
    void createProduct_assignsDisplayOrder_oneMoreThanTheCurrentMaxInThatCategory() {
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));
        when(productRepository.findMaxDisplayOrderByCategoryId(1L)).thenReturn(2);
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProductRequest request = new ProductRequest(
                null, "Napolitana", null, null, new BigDecimal("9000.00"), 1L, true, List.of(), null);

        AdminProductResponse response = productService.createProduct(request);

        assertThat(response.displayOrder()).isEqualTo(3);
    }

    @Test
    void createProduct_assignsDisplayOrderZero_whenCategoryHasNoProductsYet() {
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));
        when(productRepository.findMaxDisplayOrderByCategoryId(1L)).thenReturn(-1);
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProductRequest request = new ProductRequest(
                null, "Napolitana", null, null, new BigDecimal("9000.00"), 1L, true, List.of(), null);

        AdminProductResponse response = productService.createProduct(request);

        assertThat(response.displayOrder()).isZero();
    }

    @Test
    void updateProduct_leavesDisplayOrderUntouched() {
        Product product = productWithVariants(List.of());
        product.setDisplayOrder(7);
        when(productRepository.findByIdWithVariants(1L)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));

        ProductRequest request = new ProductRequest(
                null, "Muzzarella actualizada", null, null, BigDecimal.TEN, 1L, true, List.of(), null);

        AdminProductResponse response = productService.updateProduct(1L, request);

        assertThat(response.displayOrder()).isEqualTo(7);
    }

    @Test
    void createProduct_succeeds_withNoVariantsAtAll() {
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> {
            Product toSave = invocation.getArgument(0);
            toSave.setId(51L);
            return toSave;
        });

        ProductRequest request = new ProductRequest(
                null, "Gaseosa", null, null, new BigDecimal("2200.00"), 1L, true, List.of(), null);

        AdminProductResponse response = productService.createProduct(request);

        assertThat(response.id()).isEqualTo(51L);
        assertThat(response.variants()).isEmpty();
    }

    @Test
    void createProduct_throwsInvalidReference_whenCategoryDoesNotExist() {
        when(categoryRepository.findById(999L)).thenReturn(Optional.empty());

        ProductRequest request = new ProductRequest(
                null, "X", null, null, BigDecimal.TEN, 999L, true,
                List.of(new ProductVariantRequest(null, "Extra", BigDecimal.ONE, true)), null);

        assertThatThrownBy(() -> productService.createProduct(request))
                .isInstanceOf(InvalidReferenceException.class);
    }

    @Test
    void updateProduct_throwsResourceNotFound_whenProductDoesNotExist() {
        when(productRepository.findByIdWithVariants(99L)).thenReturn(Optional.empty());

        ProductRequest request = new ProductRequest(
                null, "X", null, null, BigDecimal.TEN, 1L, true,
                List.of(new ProductVariantRequest(null, "Extra", BigDecimal.ONE, true)), null);

        assertThatThrownBy(() -> productService.updateProduct(99L, request))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateProduct_throwsInvalidReference_whenCategoryDoesNotExist() {
        Product product = productWithVariants(List.of(
                ProductVariant.builder().id(100L).name("Extra").price(BigDecimal.ONE).active(true).build()));
        when(productRepository.findByIdWithVariants(1L)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(999L)).thenReturn(Optional.empty());

        ProductRequest request = new ProductRequest(
                null, "X", null, null, BigDecimal.TEN, 999L, true,
                List.of(new ProductVariantRequest(100L, "Extra", BigDecimal.ONE, true)), null);

        assertThatThrownBy(() -> productService.updateProduct(1L, request))
                .isInstanceOf(InvalidReferenceException.class);
    }

    @Test
    void updateProduct_preservesVariantId_whenUpdatingAnExistingVariant() {
        Product product = productWithVariants(List.of(
                ProductVariant.builder().id(100L).name("Extra queso").price(new BigDecimal("800.00")).active(true).build()));
        when(productRepository.findByIdWithVariants(1L)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));

        ProductRequest request = new ProductRequest(
                null, "Muzzarella", null, null, new BigDecimal("8000.00"), 1L, true,
                List.of(new ProductVariantRequest(100L, "Extra queso XL", new BigDecimal("1200.00"), true)), null);

        AdminProductResponse response = productService.updateProduct(1L, request);

        assertThat(response.variants()).hasSize(1);
        AdminProductVariantResponse updated = response.variants().get(0);
        assertThat(updated.id()).isEqualTo(100L);
        assertThat(updated.name()).isEqualTo("Extra queso XL");
        assertThat(updated.price()).isEqualByComparingTo("1200.00");
    }

    @Test
    void updateProduct_reconcilesUpdateAddAndRemove_inASinglePayload() {
        Product product = productWithVariants(new ArrayList<>(List.of(
                ProductVariant.builder().id(100L).name("Tapa reforzada").price(new BigDecimal("400.00")).active(true).build(),
                ProductVariant.builder().id(101L).name("Separadores").price(new BigDecimal("250.00")).active(true).build())));
        when(productRepository.findByIdWithVariants(1L)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(2L)).thenReturn(Optional.of(LIBRERIA));

        ProductRequest request = new ProductRequest(
                null, "Cuaderno", null, null, new BigDecimal("2100.00"), 2L, true,
                List.of(
                        new ProductVariantRequest(100L, "Tapa reforzada premium", new BigDecimal("500.00"), true),
                        new ProductVariantRequest(null, "Hojas rayadas", new BigDecimal("300.00"), true)
                        ), null);

        AdminProductResponse response = productService.updateProduct(1L, request);

        assertThat(response.variants()).hasSize(2);
        assertThat(response.variants()).extracting(AdminProductVariantResponse::name)
                .containsExactlyInAnyOrder("Tapa reforzada premium", "Hojas rayadas");
        assertThat(response.variants())
                .filteredOn(v -> v.name().equals("Tapa reforzada premium"))
                .extracting(AdminProductVariantResponse::id)
                .containsExactly(100L);
        assertThat(product.getVariants()).noneMatch(v -> v.getId() != null && v.getId().equals(101L));
    }

    @Test
    void updateProduct_removesAllVariants_whenPayloadVariantsIsEmpty() {
        Product product = productWithVariants(new ArrayList<>(List.of(
                ProductVariant.builder().id(100L).name("Extra queso").price(new BigDecimal("800.00")).active(true).build())));
        when(productRepository.findByIdWithVariants(1L)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));

        ProductRequest request = new ProductRequest(
                null, "Muzzarella", null, null, new BigDecimal("8000.00"), 1L, true, List.of(), null);

        AdminProductResponse response = productService.updateProduct(1L, request);

        assertThat(response.variants()).isEmpty();
    }

    @Test
    void updateProduct_throwsInvalidReference_whenVariantIdDoesNotBelongToThisProduct() {
        Product product = productWithVariants(new ArrayList<>(List.of(
                ProductVariant.builder().id(100L).name("Extra").price(BigDecimal.ONE).active(true).build())));
        when(productRepository.findByIdWithVariants(1L)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));

        ProductRequest request = new ProductRequest(
                null, "Muzzarella", null, null, BigDecimal.TEN, 1L, true,
                List.of(new ProductVariantRequest(999L, "Bogus", BigDecimal.ONE, true)), null);

        assertThatThrownBy(() -> productService.updateProduct(1L, request))
                .isInstanceOf(InvalidReferenceException.class);
    }

    @Test
    void deleteProduct_deletesIt_whenFound() {
        Product product = productWithVariants(List.of());
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));

        productService.deleteProduct(1L);

        verify(productRepository).delete(product);
    }

    @Test
    void deleteProduct_throwsResourceNotFound_whenProductDoesNotExist() {
        when(productRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.deleteProduct(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getProductsSincronizaLosPreciosSiVencieronAntesDeLeerLosProductos() {
        when(productRepository.findActiveWithVariants(null)).thenReturn(List.of());

        productService.getProducts(null);

        InOrder orden = inOrder(sincronizacionDePreciosService, productRepository);
        orden.verify(sincronizacionDePreciosService).sincronizarSiVencio();
        orden.verify(productRepository).findActiveWithVariants(null);
    }

    @Test
    void getProductSincronizaLosPreciosSiVencieronAntesDeLeerElProducto() {
        Product product = productWithVariants(List.of());
        when(productRepository.findActiveByIdWithVariants(1L)).thenReturn(Optional.of(product));

        productService.getProduct(1L);

        InOrder orden = inOrder(sincronizacionDePreciosService, productRepository);
        orden.verify(sincronizacionDePreciosService).sincronizarSiVencio();
        orden.verify(productRepository).findActiveByIdWithVariants(1L);
    }

    @Test
    void getProductsNoUsaLaSincronizacionManualQuePuedeLanzar() {
        when(productRepository.findActiveWithVariants(null)).thenReturn(List.of());

        productService.getProducts(null);

        verify(sincronizacionDePreciosService, never()).sincronizar(any());
    }

    @Test
    void elListadoDeAdministracionNoSincronizaLosPrecios() {
        when(productRepository.findAllWithVariantsForAdmin()).thenReturn(List.of());

        productService.getAllProductsForAdmin();

        verifyNoInteractions(sincronizacionDePreciosService);
    }

    @Test
    void crearUnProductoNoSincronizaLosPrecios() {
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        productService.createProduct(new ProductRequest(
                null, "Napolitana", null, null, new BigDecimal("9000.00"), 1L, true, List.of(), null));

        verifyNoInteractions(sincronizacionDePreciosService);
    }

    @Test
    void actualizarUnProductoNoSincronizaLosPrecios() {
        Product product = productWithVariants(List.of());
        when(productRepository.findByIdWithVariants(1L)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));

        productService.updateProduct(1L, new ProductRequest(
                null, "Muzzarella", null, null, BigDecimal.TEN, 1L, true, List.of(), null));

        verifyNoInteractions(sincronizacionDePreciosService);
    }

    @Test
    void borrarUnProductoNoSincronizaLosPrecios() {
        Product product = productWithVariants(List.of());
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));

        productService.deleteProduct(1L);

        verifyNoInteractions(sincronizacionDePreciosService);
    }

    @Test
    void crearUnProductoGuardaElCodigoRecortado() {
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminProductResponse response = productService.createProduct(new ProductRequest(
                "  PIZ-01  ", "Muzzarella", null, null, new BigDecimal("8000.00"), 1L, true, List.of(), null));

        ArgumentCaptor<Product> guardado = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(guardado.capture());
        assertThat(guardado.getValue().getCode()).isEqualTo("PIZ-01");
        assertThat(response.code()).isEqualTo("PIZ-01");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t"})
    void crearUnProductoConCodigoVacioOSoloEspaciosLoGuardaComoNull(String codigo) {
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminProductResponse response = productService.createProduct(new ProductRequest(
                codigo, "Muzzarella", null, null, new BigDecimal("8000.00"), 1L, true, List.of(), null));

        ArgumentCaptor<Product> guardado = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(guardado.capture());
        assertThat(guardado.getValue().getCode()).isNull();
        assertThat(response.code()).isNull();
    }

    @Test
    void actualizarUnProductoGuardaElCodigoRecortado() {
        Product product = productWithVariants(List.of());
        when(productRepository.findByIdWithVariants(1L)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));

        AdminProductResponse response = productService.updateProduct(1L, new ProductRequest(
                " PIZ-07 ", "Muzzarella", null, null, BigDecimal.TEN, 1L, true, List.of(), null));

        assertThat(product.getCode()).isEqualTo("PIZ-07");
        assertThat(response.code()).isEqualTo("PIZ-07");
    }

    @Test
    void actualizarUnProductoConCodigoVacioLeBorraElCodigo() {
        Product product = productWithVariants(List.of());
        product.setCode("PIZ-01");
        when(productRepository.findByIdWithVariants(1L)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));

        productService.updateProduct(1L, new ProductRequest(
                "   ", "Muzzarella", null, null, BigDecimal.TEN, 1L, true, List.of(), null));

        assertThat(product.getCode()).isNull();
    }

    @Test
    void crearUnProductoConElCodigoDeOtroProductoEsConflictoSinDistinguirMayusculas() {
        Product otro = productWithVariants(List.of());
        otro.setId(77L);
        otro.setCode("PIZ-01");
        codigosExistentes(otro);
        lenient().when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));

        ProductRequest request = new ProductRequest(
                "  piz-01 ", "Otra muzzarella", null, null, new BigDecimal("8000.00"), 1L, true, List.of(), null);

        assertThatThrownBy(() -> productService.createProduct(request))
                .isInstanceOf(ConflictException.class);
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    void actualizarUnProductoConElCodigoDeOtroProductoEsConflicto() {
        Product product = productWithVariants(List.of());
        product.setCode("PIZ-02");
        Product otro = productWithVariants(List.of());
        otro.setId(77L);
        otro.setCode("PIZ-01");
        codigosExistentes(product, otro);
        when(productRepository.findByIdWithVariants(1L)).thenReturn(Optional.of(product));
        lenient().when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));

        ProductRequest request = new ProductRequest(
                "Piz-01", "Fugazza", null, null, BigDecimal.TEN, 1L, true, List.of(), null);

        assertThatThrownBy(() -> productService.updateProduct(1L, request))
                .isInstanceOf(ConflictException.class);
        assertThat(product.getCode()).isEqualTo("PIZ-02");
    }

    @Test
    void actualizarUnProductoConservandoSuPropioCodigoNoEsConflicto() {
        Product product = productWithVariants(List.of());
        product.setCode("PIZ-01");
        codigosExistentes(product);
        when(productRepository.findByIdWithVariants(1L)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));

        AdminProductResponse response = productService.updateProduct(1L, new ProductRequest(
                " piz-01 ", "Muzzarella grande", null, null, BigDecimal.TEN, 1L, true, List.of(), null));

        assertThat(response.name()).isEqualTo("Muzzarella grande");
        assertThat(product.getCode()).isEqualToIgnoringCase("PIZ-01");
    }

    @Test
    void crearUnProductoSinCodigoNoChocaConOtrosProductosSinCodigo() {
        Product otro = productWithVariants(List.of());
        otro.setId(77L);
        codigosExistentes(otro);
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminProductResponse response = productService.createProduct(new ProductRequest(
                "", "Gaseosa", null, null, new BigDecimal("2200.00"), 1L, true, List.of(), null));

        assertThat(response.code()).isNull();
    }

    @Test
    void crearUnProductoSinMandarSinStockLoCreaConStock() {
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminProductResponse response = productService.createProduct(new ProductRequest(
                null, "Napolitana", null, null, new BigDecimal("9000.00"), 1L, true, List.of(), null));

        ArgumentCaptor<Product> guardado = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(guardado.capture());
        assertThat(guardado.getValue().isSinStock()).isFalse();
        assertThat(response.sinStock()).isFalse();
    }

    @Test
    void crearUnProductoMarcadoSinStockLoGuardaSinStock() {
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminProductResponse response = productService.createProduct(new ProductRequest(
                null, "Napolitana", null, null, new BigDecimal("9000.00"), 1L, true, List.of(), true));

        ArgumentCaptor<Product> guardado = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(guardado.capture());
        assertThat(guardado.getValue().isSinStock()).isTrue();
        assertThat(response.sinStock()).isTrue();
    }

    @Test
    void editarUnProductoSinMandarSinStockConservaQueEstabaSinStock() {
        Product product = productWithVariants(List.of());
        product.setSinStock(true);
        when(productRepository.findByIdWithVariants(1L)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));

        AdminProductResponse response = productService.updateProduct(1L, new ProductRequest(
                null, "Muzzarella", null, null, BigDecimal.TEN, 1L, true, List.of(), null));

        assertThat(product.isSinStock()).isTrue();
        assertThat(response.sinStock()).isTrue();
    }

    @Test
    void editarUnProductoSinMandarSinStockConservaQueTeniaStock() {
        Product product = productWithVariants(List.of());
        when(productRepository.findByIdWithVariants(1L)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));

        AdminProductResponse response = productService.updateProduct(1L, new ProductRequest(
                null, "Muzzarella", null, null, BigDecimal.TEN, 1L, true, List.of(), null));

        assertThat(product.isSinStock()).isFalse();
        assertThat(response.sinStock()).isFalse();
    }

    @Test
    void editarUnProductoConSinStockFalseLeDevuelveElStock() {
        Product product = productWithVariants(List.of());
        product.setSinStock(true);
        when(productRepository.findByIdWithVariants(1L)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));

        AdminProductResponse response = productService.updateProduct(1L, new ProductRequest(
                null, "Muzzarella", null, null, BigDecimal.TEN, 1L, true, List.of(), false));

        assertThat(product.isSinStock()).isFalse();
        assertThat(response.sinStock()).isFalse();
    }

    @Test
    void editarUnProductoConSinStockTrueLoMarcaSinStock() {
        Product product = productWithVariants(List.of());
        when(productRepository.findByIdWithVariants(1L)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));

        AdminProductResponse response = productService.updateProduct(1L, new ProductRequest(
                null, "Muzzarella", null, null, BigDecimal.TEN, 1L, true, List.of(), true));

        assertThat(product.isSinStock()).isTrue();
        assertThat(response.sinStock()).isTrue();
    }

    @Test
    void elInterruptorMarcaSinStockYDevuelveElProductoActualizado() {
        Product product = productoParaElInterruptor();

        AdminProductResponse response = productService.cambiarSinStock(1L, true);

        assertThat(product.isSinStock()).isTrue();
        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.sinStock()).isTrue();
    }

    @Test
    void elInterruptorLeDevuelveElStockAUnProductoSinStock() {
        Product product = productoParaElInterruptor();
        product.setSinStock(true);

        AdminProductResponse response = productService.cambiarSinStock(1L, false);

        assertThat(product.isSinStock()).isFalse();
        assertThat(response.sinStock()).isFalse();
    }

    @Test
    void elInterruptorNoTocaPrecioVariantesNiNingunOtroCampo() {
        Product product = productoParaElInterruptor();

        AdminProductResponse response = productService.cambiarSinStock(1L, true);

        assertThat(product.getCode()).isEqualTo("PIZ-01");
        assertThat(product.getName()).isEqualTo("Producto");
        assertThat(product.getDescription()).isEqualTo("Clásica");
        assertThat(product.getImageUrl()).isEqualTo("https://img/muzza.png");
        assertThat(product.getPrice()).isEqualByComparingTo("8000.00");
        assertThat(product.getCategory()).isSameAs(PIZZAS);
        assertThat(product.isActive()).isTrue();
        assertThat(product.getDisplayOrder()).isEqualTo(3);
        assertThat(product.getVariants()).hasSize(1);
        assertThat(product.getVariants().get(0).getId()).isEqualTo(100L);
        assertThat(product.getVariants().get(0).getName()).isEqualTo("Extra queso");
        assertThat(product.getVariants().get(0).getPrice()).isEqualByComparingTo("800.00");
        assertThat(product.getVariants().get(0).isActive()).isTrue();
        assertThat(response.price()).isEqualByComparingTo("8000.00");
        assertThat(response.variants()).extracting(AdminProductVariantResponse::id).containsExactly(100L);
        verify(productRepository, never()).delete(any(Product.class));
        verifyNoInteractions(categoryRepository);
    }

    @Test
    void elInterruptorSobreUnProductoInexistenteLanzaNoEncontrado() {
        lenient().when(productRepository.findById(99L)).thenReturn(Optional.empty());
        lenient().when(productRepository.findByIdWithVariants(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.cambiarSinStock(99L, true))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void elCatalogoPublicoIncluyeLosProductosSinStockMarcadosComoTales() {
        Product sinStock = Product.builder().id(10L).category(PIZZAS).name("Muzzarella").price(new BigDecimal("8000.00")).active(true).sinStock(true).displayOrder(0).build();
        Product conStock = Product.builder().id(11L).category(PIZZAS).name("Fugazza").price(new BigDecimal("8500.00")).active(true).displayOrder(1).build();
        when(productRepository.findActiveWithVariants(null)).thenReturn(List.of(sinStock, conStock));

        List<ProductResponse> result = productService.getProducts(null);

        assertThat(result).extracting(ProductResponse::id).containsExactly(10L, 11L);
        assertThat(result).extracting(ProductResponse::sinStock).containsExactly(true, false);
    }

    @Test
    void elDetalleDelCatalogoPublicoDevuelveUnProductoSinStock() {
        Product sinStock = Product.builder().id(10L).category(PIZZAS).name("Muzzarella").price(new BigDecimal("8000.00")).active(true).sinStock(true).displayOrder(0).build();
        when(productRepository.findActiveByIdWithVariants(10L)).thenReturn(Optional.of(sinStock));

        ProductResponse result = productService.getProduct(10L);

        assertThat(result.sinStock()).isTrue();
    }

    private Product productoParaElInterruptor() {
        Product product = productWithVariants(new ArrayList<>(List.of(
                ProductVariant.builder().id(100L).name("Extra queso").price(new BigDecimal("800.00")).active(true).build())));
        product.setCode("PIZ-01");
        product.setDescription("Clásica");
        product.setImageUrl("https://img/muzza.png");
        product.setPrice(new BigDecimal("8000.00"));
        product.setDisplayOrder(3);
        lenient().when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        lenient().when(productRepository.findByIdWithVariants(1L)).thenReturn(Optional.of(product));
        lenient().when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));
        return product;
    }

    private void codigosExistentes(Product... existentes) {
        lenient().when(productRepository.findByProveedorIdAndCodeIgnoreCase(any(), anyString())).thenAnswer(invocation -> {
            String codigo = invocation.getArgument(1);
            return Arrays.stream(existentes)
                    .filter(existente -> existente.getCode() != null && existente.getCode().equalsIgnoreCase(codigo.trim()))
                    .findFirst();
        });
        lenient().when(productRepository.findByCodeIsNotNull()).thenAnswer(invocation -> Arrays.stream(existentes)
                .filter(existente -> existente.getCode() != null)
                .toList());
    }

    private Product productWithVariants(List<ProductVariant> variants) {
        Product product = Product.builder().id(1L).category(PIZZAS).name("Producto").price(BigDecimal.TEN).active(true).displayOrder(0).build();
        List<ProductVariant> mutableVariants = variants instanceof ArrayList ? variants : new ArrayList<>(variants);
        mutableVariants.forEach(v -> v.setProduct(product));
        product.setVariants(mutableVariants);
        return product;
    }
}
