package com.catalogo.api.mapper.product.impl;

import com.catalogo.api.domain.Product;
import com.catalogo.api.domain.ProductVariant;
import com.catalogo.api.dto.response.AdminProductResponse;
import com.catalogo.api.dto.response.AdminProductVariantResponse;
import com.catalogo.api.dto.response.ProductResponse;
import com.catalogo.api.dto.response.ProductVariantResponse;
import com.catalogo.api.mapper.product.ProductMapper;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class ProductMapperImpl implements ProductMapper {

    @Override
    public ProductResponse toResponse(Product product, List<ProductVariant> variantes) {
        List<ProductVariantResponse> variants = variantes.stream()
                .map(variant -> new ProductVariantResponse(variant.getId(), variant.getName(), variant.getPrice()))
                .toList();

        return new ProductResponse(
                product.getId(),
                product.getName(),
                product.getDescription(),
                product.getImageUrl(),
                product.getPrice(),
                product.getCategory().getId(),
                variants,
                product.isSinStock());
    }

    @Override
    public AdminProductResponse toAdminResponse(Product product) {
        List<AdminProductVariantResponse> variants = product.getVariants().stream()
                .map(variant -> new AdminProductVariantResponse(
                        variant.getId(), variant.getName(), variant.getPrice(), variant.isActive()))
                .toList();

        return new AdminProductResponse(
                product.getId(),
                product.getCode(),
                product.getName(),
                product.getDescription(),
                product.getImageUrl(),
                product.getPrice(),
                product.getCategory().getId(),
                product.isActive(),
                product.getDisplayOrder(),
                variants,
                product.getProveedor() == null ? null : product.getProveedor().getId(),
                product.getProveedor() == null ? null : product.getProveedor().getNombre(),
                product.getVersion(),
                product.getCosto(),
                product.isPrecioEditadoAMano(),
                product.isSinStock());
    }
}
