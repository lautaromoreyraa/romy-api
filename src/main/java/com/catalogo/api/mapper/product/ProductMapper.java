package com.catalogo.api.mapper.product;

import com.catalogo.api.dto.response.AdminProductResponse;
import com.catalogo.api.dto.response.ProductResponse;
import com.catalogo.api.domain.Product;
import com.catalogo.api.domain.ProductVariant;
import java.util.List;

public interface ProductMapper {

    default ProductResponse toResponse(Product product) {
        return toResponse(product, product.getVariants());
    }

    ProductResponse toResponse(Product product, List<ProductVariant> variantes);

    AdminProductResponse toAdminResponse(Product product);
}
