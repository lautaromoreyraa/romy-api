package com.catalogo.api.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.dto.response.AdminCategoryResponse;
import com.catalogo.api.exception.ConflictException;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.service.category.CategoryService;
import com.catalogo.api.service.jwt.JwtService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * addFilters = false: this is about CategoryRequest validation and the
 * controller/service/GlobalExceptionHandler wiring, not the real security
 * filter chain -- that's covered by AdminSecurityIntegrationTest, including
 * the "every category endpoint 401s without a token" checklist item.
 */
@WebMvcTest(AdminCategoryController.class)
@AutoConfigureMockMvc(addFilters = false)
class AdminCategoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CategoryService categoryService;

    @MockitoBean
    private JwtService jwtService;

    private static final String VALID_BODY = """
            {"name": "Postres", "active": true}""";

    @Test
    void getCategories_returns200WithAllCategories() throws Exception {
        when(categoryService.getAllCategoriesForAdmin()).thenReturn(List.of(
                new AdminCategoryResponse(1L, "Pizzas", 0, true),
                new AdminCategoryResponse(2L, "Descontinuada", 1, false)));

        mockMvc.perform(get("/api/admin/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[1].active").value(false));
    }

    @Test
    void createCategory_returns201_whenPayloadIsValid() throws Exception {
        when(categoryService.createCategory(any())).thenReturn(new AdminCategoryResponse(10L, "Postres", 2, true));

        mockMvc.perform(post("/api/admin/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.name").value("Postres"));
    }

    /**
     * The exact case flagged in the plan: `active` missing from the JSON
     * must 400, never silently create an inactive category.
     */
    @Test
    void createCategory_returns400_whenActiveFieldIsAbsent() throws Exception {
        mockMvc.perform(post("/api/admin/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Postres"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.active").exists());
    }

    @Test
    void createCategory_returns400_whenNameIsBlank() throws Exception {
        mockMvc.perform(post("/api/admin/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "", "active": true}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.name").exists());
    }

    @Test
    void updateCategory_returns200_whenFound() throws Exception {
        when(categoryService.updateCategory(eq(1L), any())).thenReturn(new AdminCategoryResponse(1L, "Postres", 2, true));

        mockMvc.perform(put("/api/admin/categories/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Postres"));
    }

    @Test
    void updateCategory_returns404_whenNotFound() throws Exception {
        when(categoryService.updateCategory(eq(99L), any()))
                .thenThrow(new ResourceNotFoundException("Category not found: 99"));

        mockMvc.perform(put("/api/admin/categories/99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteCategory_returns204_whenDeleted() throws Exception {
        mockMvc.perform(delete("/api/admin/categories/1"))
                .andExpect(status().isNoContent());
    }

    @Test
    void deleteCategory_returns409_whenCategoryStillHasProducts() throws Exception {
        org.mockito.Mockito.doThrow(new ConflictException("Category still has products assigned to it."))
                .when(categoryService).deleteCategory(1L);

        mockMvc.perform(delete("/api/admin/categories/1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict"));
    }

    @Test
    void deleteCategory_returns404_whenCategoryDoesNotExist() throws Exception {
        org.mockito.Mockito.doThrow(new ResourceNotFoundException("Category not found: 99"))
                .when(categoryService).deleteCategory(99L);

        mockMvc.perform(delete("/api/admin/categories/99"))
                .andExpect(status().isNotFound());
    }

    @Test
    void reorderCategories_returns200WithReorderedList() throws Exception {
        when(categoryService.reorderCategories(List.of(2L, 1L))).thenReturn(List.of(
                new AdminCategoryResponse(2L, "Postres", 0, true),
                new AdminCategoryResponse(1L, "Pizzas", 1, true)));

        mockMvc.perform(put("/api/admin/categories/reorder")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderedIds": [2, 1]}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(2))
                .andExpect(jsonPath("$[1].id").value(1));
    }

    @Test
    void reorderCategories_returns400_whenOrderedIdsIsEmpty() throws Exception {
        mockMvc.perform(put("/api/admin/categories/reorder")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderedIds": []}"""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reorderCategories_returns400_whenServiceRejectsAMismatchedIdSet() throws Exception {
        when(categoryService.reorderCategories(any()))
                .thenThrow(new com.catalogo.api.exception.InvalidReferenceException(
                        "orderedIds must contain every existing category id exactly once"));

        mockMvc.perform(put("/api/admin/categories/reorder")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderedIds": [999]}"""))
                .andExpect(status().isBadRequest());
    }
}
