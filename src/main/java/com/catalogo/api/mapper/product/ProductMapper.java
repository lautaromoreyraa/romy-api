package com.catalogo.api.mapper.product;

import com.catalogo.api.dto.response.AdminProductResponse;
import com.catalogo.api.dto.response.ProductResponse;
import com.catalogo.api.domain.Product;

public interface ProductMapper {

    ProductResponse toResponse(Product product);

    AdminProductResponse toAdminResponse(Product product);
}
