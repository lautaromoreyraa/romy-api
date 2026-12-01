package com.catalogo.api.dto.response;

public record AdminCategoryResponse(Long id, String name, Integer displayOrder, Boolean active) {
}
