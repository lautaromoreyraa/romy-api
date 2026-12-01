package com.catalogo.api.service.category.impl;

import com.catalogo.api.dto.request.CategoryRequest;
import com.catalogo.api.dto.response.AdminCategoryResponse;
import com.catalogo.api.dto.response.CategoryResponse;
import com.catalogo.api.entity.Category;
import com.catalogo.api.exception.ConflictException;
import com.catalogo.api.exception.InvalidReferenceException;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.mapper.category.CategoryMapper;
import com.catalogo.api.repository.CategoryRepository;
import com.catalogo.api.repository.ProductRepository;
import com.catalogo.api.service.category.CategoryService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CategoryServiceImpl implements CategoryService {

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final CategoryMapper categoryMapper;

    @Override
    @Transactional(readOnly = true)
    public List<CategoryResponse> getActiveCategories() {
        return categoryRepository.findByActiveTrueOrderByDisplayOrderAsc().stream()
                .map(categoryMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdminCategoryResponse> getAllCategoriesForAdmin() {
        return categoryRepository.findAllByOrderByDisplayOrderAsc().stream()
                .map(categoryMapper::toAdminResponse)
                .toList();
    }

    @Override
    @Transactional
    public AdminCategoryResponse createCategory(CategoryRequest request) {
        int nextOrder = categoryRepository.findMaxDisplayOrder() + 1;

        Category category = Category.builder()
                .name(request.name())
                .displayOrder(nextOrder)
                .active(request.active())
                .build();

        return categoryMapper.toAdminResponse(categoryRepository.save(category));
    }

    @Override
    @Transactional
    public AdminCategoryResponse updateCategory(Long id, CategoryRequest request) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + id));

        category.setName(request.name());
        category.setActive(request.active());

        return categoryMapper.toAdminResponse(category);
    }

    @Override
    @Transactional
    public void deleteCategory(Long id) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + id));

        if (productRepository.existsByCategoryId(id)) {
            throw new ConflictException(
                    "Category still has products assigned to it. Move or delete them before deleting this category.");
        }

        categoryRepository.delete(category);
    }

    @Override
    @Transactional
    public List<AdminCategoryResponse> reorderCategories(List<Long> orderedIds) {
        List<Category> allCategories = categoryRepository.findAll();
        Map<Long, Category> byId = allCategories.stream()
                .collect(Collectors.toMap(Category::getId, Function.identity()));

        Set<Long> requestedIds = Set.copyOf(orderedIds);
        if (requestedIds.size() != orderedIds.size() || !requestedIds.equals(byId.keySet())) {
            throw new InvalidReferenceException(
                    "orderedIds must contain every existing category id exactly once");
        }

        for (int index = 0; index < orderedIds.size(); index++) {
            byId.get(orderedIds.get(index)).setDisplayOrder(index);
        }

        return categoryRepository.findAllByOrderByDisplayOrderAsc().stream()
                .map(categoryMapper::toAdminResponse)
                .toList();
    }
}
