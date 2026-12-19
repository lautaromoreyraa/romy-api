package com.catalogo.api.controller;

import com.catalogo.api.dto.request.ProductRequest;
import com.catalogo.api.dto.request.SinStockRequest;
import com.catalogo.api.dto.response.AdminProductResponse;
import com.catalogo.api.service.product.ProductService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/products")
@RequiredArgsConstructor
public class AdminProductController {

    private final ProductService productService;

    @GetMapping
    public List<AdminProductResponse> getProducts() {
        return productService.getAllProductsForAdmin();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AdminProductResponse createProduct(@Valid @RequestBody ProductRequest request) {
        return productService.createProduct(request);
    }

    @PutMapping("/{id}")
    public AdminProductResponse updateProduct(@PathVariable Long id, @Valid @RequestBody ProductRequest request) {
        return productService.updateProduct(id, request);
    }

    @PutMapping("/{id}/sin-stock")
    public AdminProductResponse cambiarSinStock(@PathVariable Long id, @Valid @RequestBody SinStockRequest request) {
        return productService.cambiarSinStock(id, request.sinStock());
    }

    @PostMapping("/{id}/precio-calculado")
    public AdminProductResponse volverAlPrecioCalculado(@PathVariable Long id) {
        return productService.volverAlPrecioCalculado(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteProduct(@PathVariable Long id) {
        productService.deleteProduct(id);
    }
}
