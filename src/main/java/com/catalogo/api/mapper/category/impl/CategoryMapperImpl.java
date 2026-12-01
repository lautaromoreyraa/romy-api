package com.catalogo.api.mapper.category.impl;

import com.catalogo.api.dto.response.AdminCategoryResponse;
import com.catalogo.api.dto.response.CategoryResponse;
import com.catalogo.api.entity.Category;
import com.catalogo.api.mapper.category.CategoryMapper;
import org.springframework.stereotype.Component;

@Component
public class CategoryMapperImpl implements CategoryMapper {

    @Override
    public CategoryResponse toResponse(Category category) {
        return new CategoryResponse(category.getId(), category.getName());
    }

    @Override
    public AdminCategoryResponse toAdminResponse(Category category) {
        return new AdminCategoryResponse(
                category.getId(), category.getName(), category.getDisplayOrder(), category.isActive());
    }
}
