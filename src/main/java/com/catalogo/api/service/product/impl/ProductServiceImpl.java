package com.catalogo.api.service.product.impl;

import com.catalogo.api.domain.Category;
import com.catalogo.api.domain.Product;
import com.catalogo.api.domain.ProductVariant;
import com.catalogo.api.domain.Proveedor;
import com.catalogo.api.dto.request.ProductRequest;
import com.catalogo.api.dto.request.ProductVariantRequest;
import com.catalogo.api.dto.response.AdminProductResponse;
import com.catalogo.api.dto.response.ProductResponse;
import com.catalogo.api.exception.ConflictException;
import com.catalogo.api.exception.InvalidReferenceException;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.mapper.product.ProductMapper;
import com.catalogo.api.repository.CategoryRepository;
import com.catalogo.api.repository.ProductRepository;
import com.catalogo.api.repository.ProveedorRepository;
import com.catalogo.api.service.precio.SincronizacionDePreciosService;
import com.catalogo.api.service.product.ProductService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProductServiceImpl implements ProductService {

    private static final long PROVEEDOR_PRINCIPAL = 1L;

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final ProductMapper productMapper;
    private final SincronizacionDePreciosService sincronizacionDePreciosService;
    private final ProveedorRepository proveedores;

    @Override
    @Transactional(readOnly = true)
    public List<ProductResponse> getProducts(Long categoryId) {
        sincronizacionDePreciosService.sincronizarSiVencio();
        return productRepository.findActiveWithVariants(categoryId).stream()
                .map(this::aRespuestaPublica)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ProductResponse getProduct(Long id) {
        sincronizacionDePreciosService.sincronizarSiVencio();
        Product product = productRepository.findActiveByIdWithVariants(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));

        return aRespuestaPublica(product);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdminProductResponse> getAllProductsForAdmin() {
        return productRepository.findAllWithVariantsForAdmin().stream()
                .map(productMapper::toAdminResponse)
                .toList();
    }

    @Override
    @Transactional
    public AdminProductResponse createProduct(ProductRequest request) {
        String code = normalizarCodigo(request.code());
        Proveedor proveedor = resolverProveedor(request.proveedorId(), code);
        exigirCodigoLibre(request.proveedorId(), code, null);
        Category category = requireCategory(request.categoryId());

        int nextOrder = productRepository.findMaxDisplayOrderByCategoryId(category.getId()) + 1;

        Product product = Product.builder()
                .proveedor(proveedor)
                .code(code)
                .category(category)
                .name(request.name())
                .description(request.description())
                .imageUrl(request.imageUrl())
                .price(request.price())
                .active(request.active())
                .sinStock(Boolean.TRUE.equals(request.sinStock()))
                .displayOrder(nextOrder)
                .build();

        reconcileVariants(product, request.variants());

        return productMapper.toAdminResponse(productRepository.save(product));
    }

    @Override
    @Transactional
    public AdminProductResponse updateProduct(Long id, ProductRequest request) {
        Product product = productRepository.findByIdWithVariants(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));

        String code = normalizarCodigo(request.code());
        Proveedor proveedor = resolverProveedor(request.proveedorId(), code);
        exigirCodigoLibre(request.proveedorId(), code, product.getId());
        Category category = requireCategory(request.categoryId());

        product.setProveedor(proveedor);
        product.setCode(code);
        product.setCategory(category);
        product.setName(request.name());
        product.setDescription(request.description());
        product.setImageUrl(request.imageUrl());
        product.setPrice(request.price());
        product.setActive(request.active());
        if (request.sinStock() != null) {
            product.setSinStock(request.sinStock());
        }

        reconcileVariants(product, request.variants());

        return productMapper.toAdminResponse(product);
    }

    @Override
    @Transactional
    public void deleteProduct(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
        productRepository.delete(product);
    }

    @Override
    @Transactional
    public AdminProductResponse cambiarSinStock(Long id, boolean sinStock) {
        Product product = productRepository.findByIdWithVariants(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
        product.setSinStock(sinStock);
        return productMapper.toAdminResponse(product);
    }

    private ProductResponse aRespuestaPublica(Product product) {
        return productMapper.toResponse(product, product.getVariants().stream().filter(ProductVariant::isActive).toList());
    }

    private static String normalizarCodigo(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        return code.strip();
    }

    private Proveedor resolverProveedor(Long id, String code) {
        if (id == null) {
            return code == null ? null : proveedores.getReferenceById(PROVEEDOR_PRINCIPAL);
        }
        return proveedores.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Proveedor inexistente: " + id));
    }

    private void exigirCodigoLibre(Long proveedorId, String code, Long productoActual) {
        if (code == null) {
            return;
        }
        var existente = productRepository.findByProveedorIdAndCodeIgnoreCase(
                proveedorId == null ? PROVEEDOR_PRINCIPAL : proveedorId, code);
        existente
                .filter(otro -> !otro.getId().equals(productoActual))
                .ifPresent(otro -> {
                    throw new ConflictException("El código " + code + " ya lo tiene otro producto");
                });
    }

    private void reconcileVariants(Product product, List<ProductVariantRequest> variantRequests) {
        Map<Long, ProductVariant> existingById = product.getVariants().stream()
                .filter(variant -> variant.getId() != null)
                .collect(Collectors.toMap(ProductVariant::getId, Function.identity()));

        Set<Long> incomingIds = variantRequests.stream()
                .map(ProductVariantRequest::id)
                .filter(variantId -> variantId != null)
                .collect(Collectors.toSet());

        product.getVariants().removeIf(
                variant -> variant.getId() != null && !incomingIds.contains(variant.getId()));

        for (ProductVariantRequest variantRequest : variantRequests) {
            if (variantRequest.id() == null) {
                product.getVariants().add(ProductVariant.builder()
                        .product(product)
                        .name(variantRequest.name())
                        .price(variantRequest.price())
                        .active(variantRequest.active())
                        .build());
                continue;
            }

            ProductVariant existing = existingById.get(variantRequest.id());
            if (existing == null) {
                throw new InvalidReferenceException(
                        "Variant " + variantRequest.id() + " does not belong to this product");
            }
            existing.setName(variantRequest.name());
            existing.setPrice(variantRequest.price());
            existing.setActive(variantRequest.active());
        }
    }

    private Category requireCategory(Long categoryId) {
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new InvalidReferenceException("Category not found: " + categoryId));
    }
}
