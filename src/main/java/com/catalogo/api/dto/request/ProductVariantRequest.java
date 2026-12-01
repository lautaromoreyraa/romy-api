package com.catalogo.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * {@code id} is the reconciliation key against what's already in the
 * database, not a Bean Validation concern:
 * - present, matches a variant on this product -> update in place (same id)
 * - present, doesn't match anything on this product -> rejected (400,
 *   InvalidReferenceException) -- never silently attach someone else's variant
 * - absent (null) -> a new variant
 * A variant that exists in the database but isn't referenced by any element
 * in the payload's list is deleted. See ProductService.reconcileVariants.
 *
 * <p>{@code price} is an additive delta on top of the product's base price
 * when this variant is active/selected -- not a standalone total.
 */
public record ProductVariantRequest(
        Long id,
        @NotBlank @Size(max = 100) String name,
        @NotNull @Positive BigDecimal price,
        @NotNull Boolean active) {
}
