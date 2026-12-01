package com.catalogo.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * `active` is boxed (Boolean) with @NotNull on purpose, not a primitive
 * boolean: a primitive silently defaults to false if the field is missing
 * from the JSON, which would create an inactive category nobody asked for.
 * Boxed + @NotNull turns "field omitted" into a 400, not a silent wrong
 * default.
 *
 * <p>No displayOrder here on purpose: order is never client-typed. Creation
 * always appends at the end (see CategoryServiceImpl#createCategory) and
 * reordering existing categories goes through the dedicated
 * /reorder endpoint (CategoryReorderRequest), which repositions the whole
 * list atomically instead of relying on the admin to hand-type consistent
 * numbers.
 */
public record CategoryRequest(
        @NotBlank @Size(max = 120) String name,
        @NotNull Boolean active) {
}
