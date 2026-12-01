package com.catalogo.api.controller;

import com.catalogo.api.dto.request.CategoryReorderRequest;
import com.catalogo.api.dto.request.CategoryRequest;
import com.catalogo.api.dto.response.AdminCategoryResponse;
import com.catalogo.api.service.category.CategoryService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Everything here requires a valid JWT -- enforced by SecurityConfig's
 * "/api/admin/**" rule, not by anything in this class.
 */
@RestController
@RequestMapping("/api/admin/categories")
@RequiredArgsConstructor
public class AdminCategoryController {

    private final CategoryService categoryService;

    @GetMapping
    public List<AdminCategoryResponse> getCategories() {
        return categoryService.getAllCategoriesForAdmin();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AdminCategoryResponse createCategory(@Valid @RequestBody CategoryRequest request) {
        return categoryService.createCategory(request);
    }

    @PutMapping("/{id}")
    public AdminCategoryResponse updateCategory(@PathVariable Long id, @Valid @RequestBody CategoryRequest request) {
        return categoryService.updateCategory(id, request);
    }

    // Literal "/reorder" outranks "/{id}" in Spring's path matching (exact
    // segment beats a variable at the same depth), so this never gets
    // shadowed by updateCategory/deleteCategory.
    @PutMapping("/reorder")
    public List<AdminCategoryResponse> reorderCategories(@Valid @RequestBody CategoryReorderRequest request) {
        return categoryService.reorderCategories(request.orderedIds());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCategory(@PathVariable Long id) {
        categoryService.deleteCategory(id);
    }
}
