package com.catalogo.api.service.product.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.catalogo.api.dto.request.ProductRequest;
import com.catalogo.api.dto.request.ProductVariantRequest;
import com.catalogo.api.dto.response.AdminProductResponse;
import com.catalogo.api.dto.response.AdminProductVariantResponse;
import com.catalogo.api.dto.response.ProductResponse;
import com.catalogo.api.domain.Category;
import com.catalogo.api.domain.Product;
import com.catalogo.api.domain.ProductVariant;
import com.catalogo.api.exception.InvalidReferenceException;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.mapper.product.impl.ProductMapperImpl;
import com.catalogo.api.repository.CategoryRepository;
import com.catalogo.api.repository.ProductRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Uses the real ProductMapperImpl -- see BusinessConfigServiceImplTest for why. */
@ExtendWith(MockitoExtension.class)
class ProductServiceImplTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private CategoryRepository categoryRepository;

    private ProductServiceImpl productService;

    private static final Category PIZZAS = Category.builder().id(1L).name("Pizzas").displayOrder(0).active(true).build();
    private static final Category LIBRERIA = Category.builder().id(2L).name("Librería").displayOrder(1).active(true).build();

    @BeforeEach
    void setUp() {
        productService = new ProductServiceImpl(productRepository, categoryRepository, new ProductMapperImpl());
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
        // The managed collection itself must stay untouched by the mapping.
        assertThat(muzzarella.getVariants()).hasSize(2);
    }

    /**
     * The old model excluded a product from the catalog once every variant
     * was deactivated, because the variant WAS the price -- nothing left to
     * sell. That's no longer true: the product has its own base price, so
     * it stays sellable (and visible) with zero active add-ons.
     */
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

    // --- Admin: create / update / delete -------------------------------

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
                "Napolitana", "Con albahaca", null, new BigDecimal("9000.00"), 1L, true,
                List.of(new ProductVariantRequest(null, "Extra queso", new BigDecimal("800.00"), true)));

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
                "Napolitana", null, null, new BigDecimal("9000.00"), 1L, true, List.of());

        AdminProductResponse response = productService.createProduct(request);

        assertThat(response.displayOrder()).isEqualTo(3);
    }

    @Test
    void createProduct_assignsDisplayOrderZero_whenCategoryHasNoProductsYet() {
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));
        when(productRepository.findMaxDisplayOrderByCategoryId(1L)).thenReturn(-1);
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProductRequest request = new ProductRequest(
                "Napolitana", null, null, new BigDecimal("9000.00"), 1L, true, List.of());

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
                "Muzzarella actualizada", null, null, BigDecimal.TEN, 1L, true, List.of());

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
                "Gaseosa", null, null, new BigDecimal("2200.00"), 1L, true, List.of());

        AdminProductResponse response = productService.createProduct(request);

        assertThat(response.id()).isEqualTo(51L);
        assertThat(response.variants()).isEmpty();
    }

    @Test
    void createProduct_throwsInvalidReference_whenCategoryDoesNotExist() {
        when(categoryRepository.findById(999L)).thenReturn(Optional.empty());

        ProductRequest request = new ProductRequest(
                "X", null, null, BigDecimal.TEN, 999L, true,
                List.of(new ProductVariantRequest(null, "Extra", BigDecimal.ONE, true)));

        assertThatThrownBy(() -> productService.createProduct(request))
                .isInstanceOf(InvalidReferenceException.class);
    }

    @Test
    void updateProduct_throwsResourceNotFound_whenProductDoesNotExist() {
        when(productRepository.findByIdWithVariants(99L)).thenReturn(Optional.empty());

        ProductRequest request = new ProductRequest(
                "X", null, null, BigDecimal.TEN, 1L, true,
                List.of(new ProductVariantRequest(null, "Extra", BigDecimal.ONE, true)));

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
                "X", null, null, BigDecimal.TEN, 999L, true,
                List.of(new ProductVariantRequest(100L, "Extra", BigDecimal.ONE, true)));

        assertThatThrownBy(() -> productService.updateProduct(1L, request))
                .isInstanceOf(InvalidReferenceException.class);
    }

    /**
     * The specific case flagged before coding: updating an existing
     * variant must preserve its id, not delete-and-recreate it.
     */
    @Test
    void updateProduct_preservesVariantId_whenUpdatingAnExistingVariant() {
        Product product = productWithVariants(List.of(
                ProductVariant.builder().id(100L).name("Extra queso").price(new BigDecimal("800.00")).active(true).build()));
        when(productRepository.findByIdWithVariants(1L)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));

        ProductRequest request = new ProductRequest(
                "Muzzarella", null, null, new BigDecimal("8000.00"), 1L, true,
                List.of(new ProductVariantRequest(100L, "Extra queso XL", new BigDecimal("1200.00"), true)));

        AdminProductResponse response = productService.updateProduct(1L, request);

        assertThat(response.variants()).hasSize(1);
        AdminProductVariantResponse updated = response.variants().get(0);
        assertThat(updated.id()).isEqualTo(100L);
        assertThat(updated.name()).isEqualTo("Extra queso XL");
        assertThat(updated.price()).isEqualByComparingTo("1200.00");
    }

    /**
     * The realistic case: update one, add one, and implicitly remove one
     * (by omitting it) in the same payload.
     */
    @Test
    void updateProduct_reconcilesUpdateAddAndRemove_inASinglePayload() {
        Product product = productWithVariants(new ArrayList<>(List.of(
                ProductVariant.builder().id(100L).name("Tapa reforzada").price(new BigDecimal("400.00")).active(true).build(),
                ProductVariant.builder().id(101L).name("Separadores").price(new BigDecimal("250.00")).active(true).build())));
        when(productRepository.findByIdWithVariants(1L)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(2L)).thenReturn(Optional.of(LIBRERIA));

        ProductRequest request = new ProductRequest(
                "Cuaderno", null, null, new BigDecimal("2100.00"), 2L, true,
                List.of(
                        new ProductVariantRequest(100L, "Tapa reforzada premium", new BigDecimal("500.00"), true), // update
                        new ProductVariantRequest(null, "Hojas rayadas", new BigDecimal("300.00"), true) // add
                        // 101L (Separadores) omitted -> remove
                        ));

        AdminProductResponse response = productService.updateProduct(1L, request);

        assertThat(response.variants()).hasSize(2);
        assertThat(response.variants()).extracting(AdminProductVariantResponse::name)
                .containsExactlyInAnyOrder("Tapa reforzada premium", "Hojas rayadas");
        assertThat(response.variants())
                .filteredOn(v -> v.name().equals("Tapa reforzada premium"))
                .extracting(AdminProductVariantResponse::id)
                .containsExactly(100L); // preserved, not regenerated
        assertThat(product.getVariants()).noneMatch(v -> v.getId() != null && v.getId().equals(101L));
    }

    @Test
    void updateProduct_removesAllVariants_whenPayloadVariantsIsEmpty() {
        Product product = productWithVariants(new ArrayList<>(List.of(
                ProductVariant.builder().id(100L).name("Extra queso").price(new BigDecimal("800.00")).active(true).build())));
        when(productRepository.findByIdWithVariants(1L)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(PIZZAS));

        ProductRequest request = new ProductRequest(
                "Muzzarella", null, null, new BigDecimal("8000.00"), 1L, true, List.of());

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
                "Muzzarella", null, null, BigDecimal.TEN, 1L, true,
                List.of(new ProductVariantRequest(999L, "Bogus", BigDecimal.ONE, true)));

        assertThatThrownBy(() -> productService.updateProduct(1L, request))
                .isInstanceOf(InvalidReferenceException.class);
    }

    @Test
    void deleteProduct_deletesIt_whenFound() {
        Product product = productWithVariants(List.of());
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));

        productService.deleteProduct(1L);

        org.mockito.Mockito.verify(productRepository).delete(product);
    }

    @Test
    void deleteProduct_throwsResourceNotFound_whenProductDoesNotExist() {
        when(productRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.deleteProduct(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private Product productWithVariants(List<ProductVariant> variants) {
        Product product = Product.builder().id(1L).category(PIZZAS).name("Producto").price(BigDecimal.TEN).active(true).displayOrder(0).build();
        List<ProductVariant> mutableVariants = variants instanceof ArrayList ? variants : new ArrayList<>(variants);
        mutableVariants.forEach(v -> v.setProduct(product));
        product.setVariants(mutableVariants);
        return product;
    }
}
