package com.catalogo.api.dto.response;

/**
 * Unlike the public CategoryResponse (id, name only -- already filtered to
 * active), this carries displayOrder/active so the admin panel can list
 * AND edit every category, including inactive ones (otherwise there'd be
 * no way to see, let alone re-activate, a disabled category).
 */
public record AdminCategoryResponse(Long id, String name, Integer displayOrder, Boolean active) {
}
