package com.catalogo.api.mapper.category.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.catalogo.api.dto.response.AdminCategoryResponse;
import com.catalogo.api.dto.response.CategoryResponse;
import com.catalogo.api.entity.Category;
import org.junit.jupiter.api.Test;

class CategoryMapperImplTest {

    private final CategoryMapperImpl mapper = new CategoryMapperImpl();

    @Test
    void toResponse_exposesOnlyIdAndName() {
        Category category = Category.builder().id(1L).name("Pizzas").displayOrder(0).active(true).build();

        assertThat(mapper.toResponse(category)).isEqualTo(new CategoryResponse(1L, "Pizzas"));
    }

    @Test
    void toAdminResponse_includesDisplayOrderAndActive_evenWhenInactive() {
        Category category = Category.builder().id(2L).name("Descontinuada").displayOrder(5).active(false).build();

        assertThat(mapper.toAdminResponse(category)).isEqualTo(new AdminCategoryResponse(2L, "Descontinuada", 5, false));
    }
}
