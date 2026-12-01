package com.catalogo.api.mapper.category;

import com.catalogo.api.dto.response.AdminCategoryResponse;
import com.catalogo.api.dto.response.CategoryResponse;
import com.catalogo.api.domain.Category;

public interface CategoryMapper {

    CategoryResponse toResponse(Category category);

    AdminCategoryResponse toAdminResponse(Category category);
}
