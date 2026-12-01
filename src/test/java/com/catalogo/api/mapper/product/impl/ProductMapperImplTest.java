package com.catalogo.api.mapper.product.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.catalogo.api.dto.response.AdminProductResponse;
import com.catalogo.api.dto.response.ProductResponse;
import com.catalogo.api.entity.Category;
import com.catalogo.api.entity.Product;
import com.catalogo.api.entity.ProductVariant;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProductMapperImplTest {

    private final ProductMapperImpl mapper = new ProductMapperImpl();

    private static final Category PIZZAS = Category.builder().id(1L).name("Pizzas").displayOrder(0).active(true).build();

    @Test
    void toResponse_includesOnlyActiveVariants_withoutMutatingTheEntity() {
        Product product = Product.builder().id(10L).category(PIZZAS).name("Muzzarella").price(new BigDecimal("8000.00")).active(true).displayOrder(0).build();
        product.setVariants(List.of(
                ProductVariant.builder().id(100L).product(product).name("Extra queso").price(new BigDecimal("800.00")).active(true).build(),
                ProductVariant.builder().id(101L).product(product).name("Discontinuada").price(new BigDecimal("400.00")).active(false).build()));

        ProductResponse response = mapper.toResponse(product);

        assertThat(response.price()).isEqualByComparingTo("8000.00");
        assertThat(response.variants()).hasSize(1);
        assertThat(response.variants().get(0).name()).isEqualTo("Extra queso");
        // Mapping must never touch the managed collection itself.
        assertThat(product.getVariants()).hasSize(2);
    }

    @Test
    void toAdminResponse_includesEveryVariant_activeAndInactive() {
        Product product = Product.builder().id(10L).category(PIZZAS).name("Muzzarella").price(new BigDecimal("8000.00")).active(true).displayOrder(0).build();
        product.setVariants(List.of(
                ProductVariant.builder().id(100L).product(product).name("Extra queso").price(new BigDecimal("800.00")).active(true).build(),
                ProductVariant.builder().id(101L).product(product).name("Discontinuada").price(new BigDecimal("400.00")).active(false).build()));

        AdminProductResponse response = mapper.toAdminResponse(product);

        assertThat(response.price()).isEqualByComparingTo("8000.00");
        assertThat(response.variants()).hasSize(2);
        assertThat(response.variants()).extracting(v -> v.name()).containsExactlyInAnyOrder("Extra queso", "Discontinuada");
    }
}
