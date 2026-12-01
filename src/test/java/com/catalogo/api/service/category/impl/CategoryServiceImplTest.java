package com.catalogo.api.service.category.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.catalogo.api.dto.request.CategoryRequest;
import com.catalogo.api.dto.response.AdminCategoryResponse;
import com.catalogo.api.dto.response.CategoryResponse;
import com.catalogo.api.domain.Category;
import com.catalogo.api.exception.ConflictException;
import com.catalogo.api.exception.InvalidReferenceException;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.mapper.category.impl.CategoryMapperImpl;
import com.catalogo.api.repository.CategoryRepository;
import com.catalogo.api.repository.ProductRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Uses the real CategoryMapperImpl -- see BusinessConfigServiceImplTest for why. */
@ExtendWith(MockitoExtension.class)
class CategoryServiceImplTest {

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private ProductRepository productRepository;

    private CategoryServiceImpl categoryService;

    @BeforeEach
    void setUp() {
        categoryService = new CategoryServiceImpl(categoryRepository, productRepository, new CategoryMapperImpl());
    }

    @Test
    void getActiveCategories_returnsMappedResponses_inRepositoryOrder() {
        Category pizzas = Category.builder().id(1L).name("Pizzas").displayOrder(0).active(true).build();
        Category bebidas = Category.builder().id(2L).name("Bebidas").displayOrder(1).active(true).build();
        when(categoryRepository.findByActiveTrueOrderByDisplayOrderAsc()).thenReturn(List.of(pizzas, bebidas));

        List<CategoryResponse> result = categoryService.getActiveCategories();

        assertThat(result).containsExactly(
                new CategoryResponse(1L, "Pizzas"),
                new CategoryResponse(2L, "Bebidas"));
    }

    @Test
    void getAllCategoriesForAdmin_includesInactiveOnes() {
        Category active = Category.builder().id(1L).name("Pizzas").displayOrder(0).active(true).build();
        Category inactive = Category.builder().id(2L).name("Descontinuada").displayOrder(1).active(false).build();
        when(categoryRepository.findAllByOrderByDisplayOrderAsc()).thenReturn(List.of(active, inactive));

        List<AdminCategoryResponse> result = categoryService.getAllCategoriesForAdmin();

        assertThat(result).containsExactly(
                new AdminCategoryResponse(1L, "Pizzas", 0, true),
                new AdminCategoryResponse(2L, "Descontinuada", 1, false));
    }

    @Test
    void createCategory_savesAndReturnsIt_withDisplayOrderOneMoreThanTheCurrentMax() {
        CategoryRequest request = new CategoryRequest("Postres", true);
        when(categoryRepository.findMaxDisplayOrder()).thenReturn(1);
        when(categoryRepository.save(org.mockito.ArgumentMatchers.any(Category.class))).thenAnswer(invocation -> {
            Category toSave = invocation.getArgument(0);
            toSave.setId(10L);
            return toSave;
        });

        AdminCategoryResponse response = categoryService.createCategory(request);

        assertThat(response).isEqualTo(new AdminCategoryResponse(10L, "Postres", 2, true));
    }

    @Test
    void createCategory_assignsDisplayOrderZero_whenNoCategoriesExistYet() {
        when(categoryRepository.findMaxDisplayOrder()).thenReturn(-1);
        when(categoryRepository.save(org.mockito.ArgumentMatchers.any(Category.class))).thenAnswer(invocation -> {
            Category toSave = invocation.getArgument(0);
            toSave.setId(1L);
            return toSave;
        });

        AdminCategoryResponse response = categoryService.createCategory(new CategoryRequest("Pizzas", true));

        assertThat(response.displayOrder()).isZero();
    }

    @Test
    void updateCategory_overwritesNameAndActive_butLeavesDisplayOrderUntouched() {
        Category existing = Category.builder().id(5L).name("Vieja").displayOrder(7).active(false).build();
        when(categoryRepository.findById(5L)).thenReturn(Optional.of(existing));

        AdminCategoryResponse response = categoryService.updateCategory(5L, new CategoryRequest("Nueva", true));

        assertThat(response).isEqualTo(new AdminCategoryResponse(5L, "Nueva", 7, true));
    }

    @Test
    void updateCategory_throwsResourceNotFound_whenCategoryDoesNotExist() {
        when(categoryRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> categoryService.updateCategory(99L, new CategoryRequest("X", true)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void reorderCategories_reassignsDisplayOrderToTheRequestedSequenceIndex() {
        Category a = Category.builder().id(1L).name("A").displayOrder(0).active(true).build();
        Category b = Category.builder().id(2L).name("B").displayOrder(1).active(true).build();
        when(categoryRepository.findAll()).thenReturn(List.of(a, b));
        when(categoryRepository.findAllByOrderByDisplayOrderAsc()).thenAnswer(invocation -> List.of(b, a));

        List<AdminCategoryResponse> result = categoryService.reorderCategories(List.of(2L, 1L));

        assertThat(b.getDisplayOrder()).isZero();
        assertThat(a.getDisplayOrder()).isEqualTo(1);
        assertThat(result).containsExactly(
                new AdminCategoryResponse(2L, "B", 0, true),
                new AdminCategoryResponse(1L, "A", 1, true));
    }

    @Test
    void reorderCategories_throwsInvalidReference_whenAnIdIsMissing() {
        Category a = Category.builder().id(1L).name("A").displayOrder(0).active(true).build();
        Category b = Category.builder().id(2L).name("B").displayOrder(1).active(true).build();
        when(categoryRepository.findAll()).thenReturn(List.of(a, b));

        assertThatThrownBy(() -> categoryService.reorderCategories(List.of(1L)))
                .isInstanceOf(InvalidReferenceException.class);
        assertThat(a.getDisplayOrder()).isZero();
        assertThat(b.getDisplayOrder()).isEqualTo(1);
    }

    @Test
    void reorderCategories_throwsInvalidReference_whenAnUnknownIdIsIncluded() {
        Category a = Category.builder().id(1L).name("A").displayOrder(0).active(true).build();
        when(categoryRepository.findAll()).thenReturn(List.of(a));

        assertThatThrownBy(() -> categoryService.reorderCategories(List.of(1L, 999L)))
                .isInstanceOf(InvalidReferenceException.class);
    }

    @Test
    void reorderCategories_throwsInvalidReference_whenAnIdIsDuplicated() {
        Category a = Category.builder().id(1L).name("A").displayOrder(0).active(true).build();
        Category b = Category.builder().id(2L).name("B").displayOrder(1).active(true).build();
        when(categoryRepository.findAll()).thenReturn(List.of(a, b));

        assertThatThrownBy(() -> categoryService.reorderCategories(List.of(1L, 1L)))
                .isInstanceOf(InvalidReferenceException.class);
    }

    @Test
    void deleteCategory_deletesIt_whenNoProductsReferenceIt() {
        Category category = Category.builder().id(1L).name("Vacía").displayOrder(0).active(true).build();
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(category));
        when(productRepository.existsByCategoryId(1L)).thenReturn(false);

        categoryService.deleteCategory(1L);

        verify(categoryRepository).delete(category);
    }

    @Test
    void deleteCategory_throwsConflict_andNeverDeletes_whenProductsStillReferenceIt() {
        Category category = Category.builder().id(1L).name("Pizzas").displayOrder(0).active(true).build();
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(category));
        when(productRepository.existsByCategoryId(1L)).thenReturn(true);

        assertThatThrownBy(() -> categoryService.deleteCategory(1L))
                .isInstanceOf(ConflictException.class);
        verify(categoryRepository, never()).delete(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void deleteCategory_throwsResourceNotFound_whenCategoryDoesNotExist() {
        when(categoryRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> categoryService.deleteCategory(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
