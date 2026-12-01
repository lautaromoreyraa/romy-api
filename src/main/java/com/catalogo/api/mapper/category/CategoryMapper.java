package com.catalogo.api.mapper.category;

import com.catalogo.api.dto.response.AdminCategoryResponse;
import com.catalogo.api.dto.response.CategoryResponse;
import com.catalogo.api.entity.Category;

public interface CategoryMapper {

    /** Public shape: just enough to render the catalog (id, name) -- already filtered to active elsewhere. */
    CategoryResponse toResponse(Category category);

    /** Admin shape: everything needed to list and edit, including inactive categories. */
    AdminCategoryResponse toAdminResponse(Category category);
}
