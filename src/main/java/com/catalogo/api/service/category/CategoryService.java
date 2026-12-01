package com.catalogo.api.service.category;

import com.catalogo.api.dto.request.CategoryRequest;
import com.catalogo.api.dto.response.AdminCategoryResponse;
import com.catalogo.api.dto.response.CategoryResponse;
import com.catalogo.api.exception.ConflictException;
import com.catalogo.api.exception.InvalidReferenceException;
import com.catalogo.api.exception.ResourceNotFoundException;
import java.util.List;

public interface CategoryService {

    List<CategoryResponse> getActiveCategories();

    List<AdminCategoryResponse> getAllCategoriesForAdmin();

    AdminCategoryResponse createCategory(CategoryRequest request);

    AdminCategoryResponse updateCategory(Long id, CategoryRequest request);

    void deleteCategory(Long id);

    List<AdminCategoryResponse> reorderCategories(List<Long> orderedIds);
}
