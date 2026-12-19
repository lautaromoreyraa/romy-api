package com.catalogo.api.service.product;

import com.catalogo.api.dto.request.ProductRequest;
import com.catalogo.api.dto.response.AdminProductResponse;
import com.catalogo.api.dto.response.ProductResponse;
import com.catalogo.api.exception.InvalidReferenceException;
import com.catalogo.api.exception.ResourceNotFoundException;
import java.util.List;

public interface ProductService {

    List<ProductResponse> getProducts(Long categoryId);

    ProductResponse getProduct(Long id);

    List<AdminProductResponse> getAllProductsForAdmin();

    AdminProductResponse createProduct(ProductRequest request);

    AdminProductResponse updateProduct(Long id, ProductRequest request);

    void deleteProduct(Long id);

    AdminProductResponse cambiarSinStock(Long id, boolean sinStock);

    AdminProductResponse volverAlPrecioCalculado(Long id);
}
