package com.catalogo.api.service.product.impl;

import com.catalogo.api.dto.request.ProductRequest;
import com.catalogo.api.dto.request.ProductVariantRequest;
import com.catalogo.api.dto.response.AdminProductResponse;
import com.catalogo.api.dto.response.ProductResponse;
import com.catalogo.api.domain.Category;
import com.catalogo.api.domain.Product;
import com.catalogo.api.domain.ProductVariant;
import com.catalogo.api.exception.InvalidReferenceException;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.mapper.product.ProductMapper;
import com.catalogo.api.repository.CategoryRepository;
import com.catalogo.api.repository.ProductRepository;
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

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final ProductMapper productMapper;

    @Override
    @Transactional(readOnly = true)
    public List<ProductResponse> getProducts(Long categoryId) {
        // Unlike the old variant-is-the-price model, a product with zero
        // (or zero active) variants is still fully sellable at its own
        // base price -- active is the only visibility gate now.
        return productRepository.findActiveWithVariants(categoryId).stream()
                .map(productMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ProductResponse getProduct(Long id) {
        Product product = productRepository.findActiveByIdWithVariants(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));

        return productMapper.toResponse(product);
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
        Category category = requireCategory(request.categoryId());

        int nextOrder = productRepository.findMaxDisplayOrderByCategoryId(category.getId()) + 1;

        Product product = Product.builder()
                .category(category)
                .name(request.name())
                .description(request.description())
                .imageUrl(request.imageUrl())
                .price(request.price())
                .active(request.active())
                .displayOrder(nextOrder)
                .build();

        // All-new variants: every element in the request has id == null, so
        // reconcileVariants' "update" branch never runs here -- it's exactly
        // the "add" path, N times, against an empty starting collection.
        reconcileVariants(product, request.variants());

        return productMapper.toAdminResponse(productRepository.save(product));
    }

    @Override
    @Transactional
    public AdminProductResponse updateProduct(Long id, ProductRequest request) {
        Product product = productRepository.findByIdWithVariants(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));

        Category category = requireCategory(request.categoryId());

        // displayOrder is deliberately left untouched here -- it's only
        // ever assigned on create (see above). Known edge case: moving a
        // product to a different category via this same update keeps its
        // old numeric order, which may not make sense relative to the new
        // category's products (no collision risk, just a cosmetic ordering
        // quirk) -- acceptable since a reorder-products flow wasn't asked
        // for; revisit if that changes.
        product.setCategory(category);
        product.setName(request.name());
        product.setDescription(request.description());
        product.setImageUrl(request.imageUrl());
        product.setPrice(request.price());
        product.setActive(request.active());

        reconcileVariants(product, request.variants());

        return productMapper.toAdminResponse(product);
    }

    @Override
    @Transactional
    public void deleteProduct(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
        // No pre-check needed here the way category delete needs one:
        // product_variant's FK is ON DELETE CASCADE (see V4 migration), and
        // a product has no other children.
        productRepository.delete(product);
    }

    /**
     * The delicate part of this phase: reconciles product.getVariants()
     * (the managed, persistent collection) against the incoming request
     * list, in place, so that:
     * - a request line WITH an id matching an existing variant updates that
     *   row's fields directly -- the row, and its id, are never touched by
     *   delete+recreate. This matters the day something else references a
     *   variant by id.
     * - a request line WITHOUT an id (null) becomes a brand new variant.
     * - an existing variant whose id is absent from the whole request list
     *   is removed from the collection; Product.variants' orphanRemoval
     *   deletes it from the database on flush.
     * All three can happen in the same call, which is the realistic case
     * (a bookstore product's variants rarely change by exactly one row at
     * a time).
     */
    private void reconcileVariants(Product product, List<ProductVariantRequest> variantRequests) {
        Map<Long, ProductVariant> existingById = product.getVariants().stream()
                .filter(variant -> variant.getId() != null)
                .collect(Collectors.toMap(ProductVariant::getId, Function.identity()));

        Set<Long> incomingIds = variantRequests.stream()
                .map(ProductVariantRequest::id)
                .filter(variantId -> variantId != null)
                .collect(Collectors.toSet());

        // Delete first: anything persisted that the payload didn't mention.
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
                // Either a bogus id, or one that belongs to a different
                // product -- existingById only contains this product's
                // variants, so either way it's not something we should
                // silently attach.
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
