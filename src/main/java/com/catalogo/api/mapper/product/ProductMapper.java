package com.catalogo.api.mapper.product;

import com.catalogo.api.dto.response.AdminProductResponse;
import com.catalogo.api.dto.response.ProductResponse;
import com.catalogo.api.domain.Product;

public interface ProductMapper {

    /**
     * Public shape: only active variants. A product that maps down to zero
     * variants here (every one individually deactivated) is still
     * returned as-is -- whether to drop it from a listing is
     * ProductServiceImpl's call, not the mapper's.
     */
    ProductResponse toResponse(Product product);

    /** Admin shape: every variant, active or not. */
    AdminProductResponse toAdminResponse(Product product);
}
