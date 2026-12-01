package com.catalogo.api.service.product;

import com.catalogo.api.dto.request.ProductRequest;
import com.catalogo.api.dto.response.AdminProductResponse;
import com.catalogo.api.dto.response.ProductResponse;
import com.catalogo.api.exception.InvalidReferenceException;
import com.catalogo.api.exception.ResourceNotFoundException;
import java.util.List;

public interface ProductService {

    /** @param categoryId optional filter; pass null for every active product. */
    List<ProductResponse> getProducts(Long categoryId);

    /** @throws ResourceNotFoundException if not found, inactive, or left with zero active variants. */
    ProductResponse getProduct(Long id);

    List<AdminProductResponse> getAllProductsForAdmin();

    /** @throws InvalidReferenceException if categoryId doesn't exist. */
    AdminProductResponse createProduct(ProductRequest request);

    /**
     * @throws ResourceNotFoundException if the product doesn't exist.
     * @throws InvalidReferenceException if categoryId doesn't exist, or a
     * variant id in the payload doesn't belong to this product. See
     * ProductServiceImpl.reconcileVariants for the full rule (update in
     * place / add / remove, all in the same call).
     */
    AdminProductResponse updateProduct(Long id, ProductRequest request);

    /** @throws ResourceNotFoundException if the product doesn't exist. */
    void deleteProduct(Long id);
}
