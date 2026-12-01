package com.catalogo.api.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import org.hibernate.validator.constraints.URL;

/**
 * {@code price} is the product's base price -- always required, since a
 * product must be sellable on its own even with zero variants.
 *
 * <p>{@code variants} is deliberately NOT {@code @NotEmpty}: variants are
 * optional additive add-ons now (toppings, sauces), not a required part of
 * the product. A missing key deserializes to null, which the compact
 * constructor below normalizes to an empty list, so the service layer
 * never has to null-check it.
 *
 * <p>No displayOrder here on purpose, same reasoning as CategoryRequest:
 * it's never client-typed. Creation always appends at the end of the
 * chosen category (see ProductServiceImpl#createProduct); there's no
 * reorder-products endpoint (unlike categories) because it wasn't asked
 * for -- an existing product's order is simply left untouched by updates.
 */
public record ProductRequest(
        @NotBlank @Size(max = 150) String name,
        @Size(max = 1000) String description,
        @Size(max = 500) @URL String imageUrl,
        @NotNull @PositiveOrZero BigDecimal price,
        @NotNull Long categoryId,
        @NotNull Boolean active,
        @Valid List<ProductVariantRequest> variants) {

    public ProductRequest {
        if (variants == null) {
            variants = List.of();
        }
    }
}
