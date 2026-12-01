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

    /** displayOrder is never taken from the request -- new categories always append at the end. */
    AdminCategoryResponse createCategory(CategoryRequest request);

    /** @throws ResourceNotFoundException if the category doesn't exist. */
    AdminCategoryResponse updateCategory(Long id, CategoryRequest request);

    /**
     * @throws ResourceNotFoundException if the category doesn't exist.
     * @throws ConflictException if the category still has products assigned to it.
     */
    void deleteCategory(Long id);

    /**
     * Repositions every category in one shot: displayOrder becomes the index
     * of each id within {@code orderedIds}.
     *
     * @throws InvalidReferenceException if orderedIds doesn't contain
     *     exactly the set of existing category ids (missing, unknown, or
     *     duplicated ids)
     */
    List<AdminCategoryResponse> reorderCategories(List<Long> orderedIds);
}
